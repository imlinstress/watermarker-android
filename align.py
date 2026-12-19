#!/usr/bin/env python3
"""Align stored ZIP entries to 4-byte boundaries. Preserves original compressed data."""
import sys, os, struct, zipfile, zlib

def iana_dos_time(dt):
    return dt[3] << 11 | dt[4] << 5 | dt[5] // 2

def iana_dos_date(dt):
    return (dt[0] - 1980) << 9 | dt[1] << 5 | dt[2]

def align_apk(apk_path):
    tmp_path = apk_path + '.tmp'

    with open(apk_path, 'rb') as f:
        orig = f.read()

    with zipfile.ZipFile(apk_path, 'r') as z:
        infos = list(z.infolist())

    # Compute original data offsets and read raw compressed data
    entries = []
    for info in infos:
        with open(apk_path, 'rb') as f:
            f.seek(info.header_offset + 4)
            lh_ver = struct.unpack('<H', f.read(2))[0]
            f.seek(info.header_offset + 28)
            ex_len = struct.unpack('<H', f.read(2))[0]
            data_off = info.header_offset + 30 + len(info.filename) + ex_len
            raw_data = orig[data_off:data_off + info.compress_size]
        entries.append((info, raw_data, lh_ver))

    buf = bytearray()
    offsets = {}

    for info, raw_data, lh_ver in entries:
        name = info.filename.encode('utf-8')
        stored = info.compress_size == info.file_size
        comp = zipfile.ZIP_STORED if stored else zipfile.ZIP_DEFLATED
        cs = info.compress_size
        us = info.file_size
        crc = info.CRC

        extra = b''
        if stored:
            hdr_sz = 30 + len(name)
            pad = (4 - (len(buf) + hdr_sz) % 4) % 4
            extra = b'\x00' * pad

        hdr_flags = 2048 if any(b > 127 for b in name) else 0

        hdr = struct.pack('<IHHHHHIII', 0x04034b50, lh_ver, hdr_flags, comp,
                         iana_dos_time(info.date_time),
                         iana_dos_date(info.date_time),
                         crc & 0xffffffff, cs & 0xffffffff, us & 0xffffffff)
        hdr += struct.pack('<HH', len(name), len(extra)) + name + extra
        offsets[name] = len(buf)
        buf.extend(hdr)
        buf.extend(raw_data)

    cd_off = len(buf)

    for info, raw_data, lh_ver in entries:
        name = info.filename.encode('utf-8')
        stored = info.compress_size == info.file_size
        comp = zipfile.ZIP_STORED if stored else zipfile.ZIP_DEFLATED
        cs = info.compress_size
        us = info.file_size
        crc = info.CRC
        off = offsets[name]
        cd_flags = 2048 if any(b > 127 for b in name) else 0

        cd = struct.pack('<IHHHHHHIIIHHHHHII',
            0x02014b50, lh_ver, lh_ver, cd_flags, comp,
            iana_dos_time(info.date_time),
            iana_dos_date(info.date_time),
            crc & 0xffffffff, cs & 0xffffffff, us & 0xffffffff,
            len(name), 0, 0, 0, 0, 0, off)
        cd += name
        buf.extend(cd)

    cd_sz = len(buf) - cd_off
    n = len(entries)
    buf.extend(struct.pack('<IHHHHIIH', 0x06054b50, 0, 0, n, n, cd_sz, cd_off, 0))

    with open(tmp_path, 'wb') as f:
        f.write(buf)
    os.replace(tmp_path, apk_path)

    ok = True
    with zipfile.ZipFile(apk_path, 'r') as z:
        with open(apk_path, 'rb') as f:
            for info in z.infolist():
                if info.compress_size == info.file_size:
                    n = info.filename.encode('utf-8')
                    f.seek(info.header_offset + 28)
                    ex_len = struct.unpack('<H', f.read(2))[0]
                    data_off = info.header_offset + 30 + len(n) + ex_len
                    if data_off % 4 != 0:
                        print(f'WARN: {info.filename} data_off={data_off} not aligned')
                        ok = False
    return ok

if __name__ == '__main__':
    ok = align_apk(sys.argv[1])
    print(f'Alignment: {"OK" if ok else "FAILED"}')
    sys.exit(0 if ok else 1)
