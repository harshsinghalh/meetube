import unittest
from assess_ranges import assess


class RangeTest(unittest.TestCase):
    def test_bounds(self):
        def run(version, until='fixed', start='1.0.0-rc-1'):
            return assess(dict(version=version, exact=False, ranges=[
                dict(type='ECOSYSTEM', events=[dict(introduced=start), {until: '2.3.1'}])]))
        self.assertEqual('outside', run('0.5.0'))
        self.assertEqual('outside', run('2.3.1'))
        self.assertEqual('match', run('2.3.1', 'last_affected'))
        self.assertEqual('match', run('1.0.0'))
        self.assertEqual('match', run('2.3.1-rc2'))
        self.assertEqual('manual', run('2.3.1-android'))
        self.assertEqual('manual', run('2.0-SNAPSHOT'))
        self.assertEqual('manual', run('2.0', 'invalid'))
        self.assertEqual('outside', run('2.10.1'))
        self.assertEqual('match', assess({'exact': True}))


if __name__ == '__main__':
    unittest.main()
