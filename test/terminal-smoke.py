#!/usr/bin/env python3
"""Exercise terminal input/resize/restore against synthetic data, without Oracle."""
from pathlib import Path
import errno
import fcntl
import os
import pty
import select
import signal
import sys
import struct
import termios
import time

ROOT = Path(__file__).resolve().parents[1]
os.chdir(ROOT)
pid, master = pty.fork()
if pid == 0:
    os.environ['TERM'] = 'xterm-256color'
    fcntl.ioctl(0, termios.TIOCSWINSZ, struct.pack('HHHH', 35, 120, 0, 0))
    java = str(Path(os.environ['JAVA_HOME']) / 'bin/java') if os.environ.get('JAVA_HOME') else 'java'
    os.execvp(java, [java, '-Djava.awt.headless=true', '-cp',
                     'test/output/main:test/output/test:lib/*',
                     'com.dom.waitmonitor.TerminalDashboardTest'])
original = termios.tcgetattr(master)
output = bytearray()

def wait_for(text, timeout=10):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if text in output:
            return
        if select.select([master], [], [], 0.1)[0]:
            try:
                data = os.read(master, 65536)
            except OSError as error:
                if error.errno == errno.EIO:
                    break
                raise
            if not data:
                break
            output.extend(data)
    raise AssertionError(f'Terminal did not produce {text!r}: {bytes(output)[-2000:]!r}')

try:
    wait_for(b'First DB')
    os.write(master, b']')
    wait_for(b'Second DB')
    os.write(master, b'\t')
    wait_for(b'Sessions disabled')
    fcntl.ioctl(master, termios.TIOCSWINSZ, struct.pack('HHHH', 24, 80, 0, 0))
    os.kill(pid, signal.SIGWINCH)
    os.write(master, b'\x03' if '--ctrl-c' in sys.argv else b'q')
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline:
        ended, status = os.waitpid(pid, os.WNOHANG)
        if ended:
            assert os.waitstatus_to_exitcode(status) == 0, status
            restored = termios.tcgetattr(master)
            assert restored[:6] == original[:6], f'Terminal flags/speeds were not restored: {original[:6]!r} -> {restored[:6]!r}'
            for key in (termios.VINTR, termios.VEOF, termios.VERASE, termios.VKILL, termios.VMIN, termios.VTIME):
                assert restored[6][key] == original[6][key], f'Terminal editing key {key} was not restored'
            print('PASS: terminal input, database/view switching, resize and clean exit with restored terminal modes and editing keys')
            break
        if select.select([master], [], [], 0.1)[0]:
            try:
                output.extend(os.read(master, 65536))
            except OSError:
                pass
    else:
        raise AssertionError('Terminal did not exit within 10 seconds')
finally:
    try:
        os.kill(pid, signal.SIGKILL)
        os.waitpid(pid, 0)
    except ProcessLookupError:
        pass
    os.close(master)
