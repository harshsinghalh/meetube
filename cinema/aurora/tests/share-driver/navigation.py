"""Generate the exact TinyDroid debug navigation scripts, for an offline 360 x 720 guest."""
import argparse

QUEUE = 'tap 175 125'
LIBRARY = 'tap 283 124'
SAVE_TAB = 'tap 64 124'
COBALT = 'tap 245 370'
CALLER = 'app org.aurora.testshare'


def taps(cycles, interval):
    return [operation for _ in range(cycles)
            for button in (QUEUE, LIBRARY, SAVE_TAB)
            for operation in (button, f'wait {interval}')]


def navigation():
    return [
        'wait 24000', CALLER, 'wait 75000', 'shot /entry.png', 'jank on',
        QUEUE, 'wait 6000', 'shot /queue.png', LIBRARY, 'wait 7000', 'shot /library.png',
        SAVE_TAB, 'wait 4000', COBALT, 'wait 8000', 'shot /cobalt.png', 'jank off nav', 'mem',
        *taps(2, 900)[:-1], 'wait 7000', 'shot /return.png', 'mem',
    ]


def stress():
    return [
        'wait 18000', CALLER, 'wait 36000', COBALT, 'wait 4000', 'shot /initial.png',
        'mem', 'jank on', *taps(40, 180), 'wait 6000', 'jank off rapid', 'mem',
        'shot /after.png', 'rotate 1', 'wait 9000', 'shot /wide.png',
        'rotate 0', 'wait 10000', 'shot /restored.png', 'mem',
    ]


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mode', choices=['navigation', 'stress'])
    print('; '.join(stress() if parser.parse_args().mode == 'stress' else navigation()))
