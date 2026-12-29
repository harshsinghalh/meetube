"""Generate command-only synthetic fixtures for functional evaluation. No microphone input."""
import argparse
import concurrent.futures
import csv
import pathlib
import subprocess

def write(row):
    ident = row["case_id"]
    if not (ident.startswith(("EN-", "HI-", "MIX-")) and ident.split("-")[1].isdigit()
            and ident.count("-") == 1):
        raise ValueError("Unexpected command identifier")
    voice = {"English":"en-us", "Hindi":"hi", "Hinglish":"en-gb"}[row["language"]]
    cmd = [args.espeak]
    if args.path:
        cmd.append("--path="+args.path)
    wav = subprocess.check_output(cmd + ["-v", voice, "-s", "145", "--stdout", "--stdin"],
                                  input=row["utterance"].encode("utf-8"))
    samples = subprocess.check_output(["ffmpeg","-nostdin","-loglevel","error","-threads","1",
                                       "-i","pipe:0","-ar","16000","-ac","1","-f","s16le","pipe:1"],
                                      input=wav)
    if len(samples) < 320:
        raise ValueError("Missing samples " + ident)
    (args.destination / (ident+".pcm")).write_bytes(samples)

parser=argparse.ArgumentParser()
parser.add_argument("cases", type=pathlib.Path)
parser.add_argument("destination", type=pathlib.Path)
parser.add_argument("--espeak", default="espeak-ng")
parser.add_argument("--path")
args=parser.parse_args()
args.destination.mkdir(parents=True, exist_ok=True)
with args.cases.open(encoding='utf-8-sig') as f:
    rows = list(csv.DictReader(f))
with concurrent.futures.ThreadPoolExecutor(2) as pool:
    list(pool.map(write, rows))
print("Generated", len(rows), "synthetic clips")
