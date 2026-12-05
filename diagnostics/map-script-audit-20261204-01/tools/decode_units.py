"""Read Warcraft III v1/v2 unit-object data as inert bytes and emit selected records."""
import json
import re
import struct
import sys
from pathlib import Path

source = Path(sys.argv[1])
is_ability = source.suffix.lower() == '.w3a'
output_name = 'selected-abilities.json' if is_ability else 'selected-units.json'
output = Path(sys.argv[2])
output.mkdir()  # Require a new, empty destination.
wanted = set(sys.argv[3:])
data = source.read_bytes()
pos = 0

def take(n):
    global pos
    if n < 0 or pos + n > len(data):
        raise ValueError('Truncated object data')
    value = data[pos:pos + n]
    pos += n
    return value

def integer():
    return struct.unpack('<i', take(4))[0]

def rawcode():
    return take(4).decode('ascii')

def text():
    global pos
    end = data.index(b'\0', pos)
    value = data[pos:end].decode('utf-8', errors='replace')
    pos = end + 1
    return value

strings = {}
wts = source.with_suffix('.wts')
if wts.exists():
    strings = {int(k): v.strip() for k, v in re.findall(r'STRING\s+(\d+)[^{]*\{(.*?)\}', wts.read_text(encoding='utf-8-sig'), re.S)}
version = integer()
if version not in (1, 2):
    raise ValueError(f'Unsupported unit data version {version}')
records = {}
for table in ('original', 'custom'):
    for _ in range(integer()):
        base = rawcode()
        new = rawcode()
        unit_id = new if new != '\0' * 4 else base
        record = {'id': unit_id, 'base': base, 'table': table, 'fields': {}}
        for _ in range(integer()):
            offset = pos
            field = rawcode()
            kind = integer()
            if is_ability:
                level, column = integer(), integer()
                field = f'{field}[{level},{column}]'
            if kind == 0:
                value = integer()
            elif kind in (1, 2):
                value = struct.unpack('<f', take(4))[0]
            elif kind == 3:
                value = text()
            else:
                raise ValueError(f'Invalid field type {kind}')
            take(4)
            entry = {'value': value, 'byte_offset': offset}
            if isinstance(value, str) and re.fullmatch(r'TRIGSTR_\d+', value):
                entry['resolved'] = strings.get(int(value[8:]), value)
            record['fields'][field] = entry
        records[unit_id] = record
if pos != len(data):
    raise ValueError(f'Unparsed bytes: {len(data) - pos}')
for unit_id in tuple(wanted):
    for field in ('ubui', 'utra'):
        built = records.get(unit_id, {}).get('fields', {}).get(field, {}).get('value', '')
        if isinstance(built, str):
            wanted.update(built.split(','))
selected = {key: records[key] for key in sorted(wanted) if key in records}
with (output / output_name).open('x', encoding='utf-8') as stream:
    json.dump({'source': str(source), 'version': version, 'objects': selected}, stream, ensure_ascii=False, indent=2)
for key, record in selected.items():
    fields = record['fields']
    shown = fields if is_ability else {k: fields[k] for k in ('unam','ubui','utra','ugol','ulum','ubld','umvs','umvt','uabi','uhab') if k in fields}
    print(key, record['base'], json.dumps(shown, ensure_ascii=True))
print('decoded=' + str(output / output_name))
