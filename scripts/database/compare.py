"""Compare generated trees including missing/extra files; never writes artifacts."""
import sys
import difflib
from pathlib import Path

def compare(expected, actual):
    def contents(root):
        return {str(p.relative_to(root)): p.read_bytes() for p in root.rglob('*') if p.is_file()}
    left, right = contents(Path(expected)), contents(Path(actual))
    changed = sorted(k for k in left.keys() | right.keys() if left.get(k) != right.get(k))
    if changed:
        details=[]
        for name in changed:
            if name.endswith('.json'):
                before=left.get(name,b'').decode().splitlines()
                after=right.get(name,b'').decode().splitlines()
                details.extend(list(difflib.unified_diff(before,after,fromfile='committed/'+name,tofile='generated/'+name))[:100])
        raise ValueError('Database docs drift: ' + ', '.join(changed) + '\n' + '\n'.join(details) + '\nRun: scripts/generate-database-docs')

if __name__ == '__main__':
    try:
        compare(sys.argv[1], sys.argv[2])
    except ValueError as error:
        print(error, file=sys.stderr)
        sys.exit(1)
