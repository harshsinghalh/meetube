"""Replay the supplied Command-Cases.csv without copying personal inputs into Git.

Only exercises final text routing. A transcript alone has no information about
screen, source availability, wake status, interim results or confirmations.
Run from the project root with a JDK on PATH. For an optional synthetic
speech comparison provide a TSV with case_id, en and hi columns containing
English and Hindi decodes of the same mixed audio. Score only the requested
model for each single-language case. Empty decodes stay empty.
Neither mode dispatches actions or measures real device or speaker accuracy.
"""
import argparse
import csv
import json
from pathlib import Path
import subprocess
import tempfile
import unicodedata

PACKAGE = 'com.newtube.mobile.ui.hable'
SOURCE = Path('mobile/src/stmobile/java') / PACKAGE.replace('.', '/')
# Six scenarios in each language need a live source, turn or player state.
CONTEXT = {16, 17, 33, 36, 38, 39}

PROBE = """
package com.newtube.mobile.ui.hable;
import java.io.*;
import java.nio.charset.StandardCharsets;
public final class CommandProbe {
    static String slots(Command c) {
        String slot = c.kind + ":" + c.amount + ":" + c.text;
        return c.second == null ? slot : slot + "+" + slots(c.second);
    }
    public static void main(String[] args) throws IOException {
        var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        for (String line; (line = input.readLine()) != null; ) {
            String[] parts = line.split("\t", -1);
            if (parts.length == 1) System.out.println(slots(Command.parse(line)));
            else if (parts.length == 2) System.out.println(slots(Command.parse(parts[0])) + "\t"
                     + slots(Command.parse(parts[1])) + "\t" + slots(Command.consensus(parts[0], parts[1])));
            else throw new IllegalArgumentException("Unexpected column count");
        }
    }
}
"""


def expected(row):
    label = row['expected_intent_or_disposition']
    if label == 'FIND literal':
        query = {'English': 'pause music', 'Hindi': 'गाना रोको', 'Hinglish': 'Pause music'}
        return 'FIND:0:' + query[row['language']]
    if label in ('NO_ACTION', 'CLARIFY'):
        return 'UNKNOWN:0:'
    slots = []
    for operation in label.split(' and '):
        kind, _, value = operation.partition(' ')
        if value in ('en', 'hi'):
            slots.append(kind + ':1:' + ('english' if value == 'en' else 'hindi'))
        else:
            if value in ('on', 'off'):
                value = '1' if value == 'on' else ('-1' if kind == 'CAPTIONS' else '0')
            slots.append(f'{kind}:{int(value or 0)}:')
    return '+'.join(slots)


def replay(path, output, synthetic):
    with path.open(encoding='utf-8-sig', newline='') as source:
        rows = list(csv.DictReader(source))
    ids = {f'{key}-{i:02d}' for key in ('EN', 'HI', 'MIX') for i in range(1, 41)}
    if len(rows) != len(ids) or {r['case_id'] for r in rows} != ids:
        raise ValueError('Expected the complete 120-row Habble command matrix')
    source_text = ''.join(r['utterance'] + '\n' for r in rows)
    if synthetic:
        with synthetic.open(encoding='utf-8-sig', newline='') as tsv:
            examples = list(csv.DictReader(tsv, delimiter='\t'))
        inputs = {r['case_id']: (r['en'], r['hi']) for r in examples}
        if inputs.keys() != ids or len(examples) != len(rows):
            raise ValueError('Keep all case IDs and both columns even if inference failed')
        source_text = ''.join('\t'.join(inputs[r['case_id']]) + '\n' for r in rows)
    with tempfile.TemporaryDirectory() as root:
        probe = Path(root) / 'CommandProbe.java'
        probe.write_text(PROBE, encoding='utf-8')
        subprocess.run(['javac', '-encoding', 'UTF-8', '-d', root, SOURCE / 'Command.java', probe],
                       check=True)
        actual = subprocess.run(['java', '-Dfile.encoding=UTF-8', '-cp', root, PACKAGE + '.CommandProbe'],
                                input=source_text, capture_output=True, check=True,
                                encoding='utf-8').stdout.splitlines()
        if len(actual) != len(rows):
            raise ValueError('Input matrix requires single-line text per example')
    if synthetic:
        compare_speech(rows, inputs, actual, output)
        return
    counts = {}
    results = []
    failures = []
    for row, observation in zip(rows, actual):
        case = row['case_id']
        stats = counts.setdefault(row['language'], dict(passed=0, failed=0, needs_context=0))
        if int(case.split('-')[-1]) in CONTEXT:
            status = 'needs_context'
        elif expected(row) == observation:
            status = 'passed'
        else:
            failures.append(case)
            status = 'failed'
        stats[status] += 1
        # Omit transcript and search query from reports.
        parsed = observation.partition(':')[0] if observation.startswith('FIND:') else observation
        results.append([case, status, parsed, 'UNRUN', 'UNRUN'])
    if output:
        with output.open('w', encoding='utf-8', newline='') as report:
            writer = csv.writer(report, lineterminator='\n')
            writer.writerow(['case_id', 'parser', 'parsed_slots', 'player_dispatch', 'recorded_speech'])
            writer.writerows(results)
    print('Final text only. Context-sensitive scenarios are observations, excluded from the score.')
    print(json.dumps(counts, ensure_ascii=False))
    if failures:
        raise SystemExit('Parser mismatches ' + ', '.join(failures))


def distance(original, hypothesis):
    """Insertion, deletion and substitution count with a rolling DP row."""
    previous = list(range(len(hypothesis) + 1))
    for i, a in enumerate(original, 1):
        current = [i]
        for j, b in enumerate(hypothesis, 1):
            current.append(min(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + (a != b)))
        previous = current
    return previous[-1]


def units(text):
    # No transliteration or translation. Script changes count as differences.
    text = unicodedata.normalize('NFC', text).casefold()
    words = ''.join(' ' if unicodedata.category(c).startswith('P') else c for c in text).split()
    return words, ''.join(words)


def disposition(row, slot):
    if int(row['case_id'].split('-')[-1]) in CONTEXT:
        return 'context'
    target = expected(row)
    if target == 'UNKNOWN:0:':
        return 'abstained' if slot in ('UNKNOWN:0:', 'CANCEL:0:') else 'unsafe_proposal'
    if slot == target:
        return 'correct'
    if slot == 'UNKNOWN:0:':
        return 'missed'
    return 'wrong'


def compare_speech(rows, inputs, actual, output):
    """Compare fixed decoders and strict agreement without cherry-picking a winner."""
    result = []
    counts = {}
    for row, observed in zip(rows, actual):
        key, lang = row['case_id'], row['language']
        en, hi, both = observed.split('\t')
        reference = units(row['utterance'])
        for name, slot, hypothesis in zip(('en', 'hi', 'consensus'), (en, hi, both), (*inputs[key], None)):
            if lang != 'Hinglish' and name != {'English': 'en', 'Hindi': 'hi'}[lang]:
                continue
            language_stats = counts.setdefault(lang, {})
            stats = language_stats.setdefault(name, dict(correct=0, missed=0, wrong=0, abstained=0,
                                                          unsafe_proposal=0, context=0))
            state = disposition(row, slot)
            stats[state] += 1
            if hypothesis is not None:
                for measure, ref, received in zip(('word', 'char'), reference, units(hypothesis)):
                    stats[measure + '_edits'] = stats.get(measure + '_edits', 0) + distance(ref, received)
                    stats[measure + '_ref'] = stats.get(measure + '_ref', 0) + len(ref)
            result.append([key, name, state, slot.partition(':')[0] if slot.startswith('FIND:') else slot])
        # Review only, never dispatch. Exposes whether a disambiguation prompt
        # could help when exactly one of the two transcripts is actionable.
        if lang == 'Hinglish' and disposition(row, both) != 'context':
            review = language_stats.setdefault('one_candidate', dict(correct=0, wrong=0, unsafe_proposal=0,
                                                                     abstained=0, conflict=0))
            if (en == 'UNKNOWN:0:') != (hi == 'UNKNOWN:0:'):
                review[disposition(row, hi if en == 'UNKNOWN:0:' else en)] += 1
            elif en != hi:
                review['conflict'] += 1
    for stats in counts.values():
        for mode in ('en', 'hi'):
            if mode not in stats:
                continue
            for measure in ('word', 'char'):
                scores = stats[mode]
                scores[measure + '_error_rate'] = round(scores[measure + '_edits'] / scores[measure + '_ref'], 4)
    if output:
        with output.open('w', encoding='utf-8', newline='') as target:
            writer = csv.writer(target, lineterminator='\n')
            writer.writerow(['case_id', 'decoder', 'synthetic_parser', 'parsed_slots'])
            writer.writerows(result)
    print('Synthetic observations only. Per language, 28 actionable, 6 ambiguous or negative, 6 context.')
    print('Word and character edits use all 40 cases in each language with original scripts preserved.')
    print(json.dumps(counts, ensure_ascii=False, indent=2))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('cases', type=Path)
    parser.add_argument('--report', type=Path)
    parser.add_argument('--synthetic', type=Path, help='TSV of same-audio en and hi synthetic decodes')
    args = parser.parse_args()
    replay(args.cases, args.report, args.synthetic)
