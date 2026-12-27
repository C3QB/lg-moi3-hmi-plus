"""Use the ARM fixture executable with a mock stock trace sink and display API."""
import json
import os
from pathlib import Path
import socketserver
import subprocess
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from tempfile import TemporaryDirectory
from threading import Thread
import unittest


DISPLAY = '/displaymanagement/displays/native'
STREAM = '/displaymanagement/streamParameters/native'
SURFACE = '/displaymanagement/renderingSurfaces/native'


class Trace(socketserver.BaseRequestHandler):
    def handle(self):
        self.request.recv(4096)
        self.request.sendall(b'\x00\x01factory PC trace record\n')


class Rsi(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass

    def respond(self, value):
        data = json.dumps(value).encode()
        self.send_response(200)
        self.send_header('Content-Length', str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        surface = dict(uri=SURFACE, name='navi-kombi-renderingsurface', display=DISPLAY,
                       width=1280, height=480, internalIdentifier='33',
                       streamParameters=STREAM if self.server.linked else {})
        values = {
            DISPLAY.rsplit('/', 1)[0]: [dict(name='navi-kombi-display', uri=DISPLAY)],
            STREAM.rsplit('/', 1)[0]: [dict(name='navi-kombi-streamparameters', uri=STREAM,
                                           ip='ff14::2:4%lo', port=42800)],
            SURFACE.rsplit('/', 1)[0]: [surface],
            SURFACE: surface,
        }
        self.respond(values[self.path])

    def do_POST(self):
        value = json.loads(self.rfile.read(int(self.headers['Content-Length'])))
        self.server.mutations.append((self.path, value))
        if self.path == SURFACE:
            self.server.linked = bool(value['streamParameters'])
        self.respond({'status': 'ok'})


@unittest.skipUnless(os.environ.get('CARPLAY_HANDOVER_PROBE'), 'requires the ARM handover probe')
class HandoverTest(unittest.TestCase):
    def check_route(self, mode, packet):
        with TemporaryDirectory() as work, ThreadingHTTPServer(('127.0.0.1', 0), Rsi) as rsi, \
                socketserver.ThreadingTCPServer(('127.0.0.1', 0), Trace) as trace:
            rsi.linked = mode == 'park'
            rsi.mutations = []
            for server in (rsi, trace):
                Thread(target=server.serve_forever, daemon=True).start()
            try:
                proc = Path(work)
                (proc/'314/fd').mkdir(parents=True)
                (proc/'314/cmdline').write_bytes(b'/lge/app_ro/graphics/multi-display/multi-screen-server\0')
                (proc/'314/fd/7').symlink_to('socket:[12345]')
                (proc/'net').mkdir()
                (proc/'net/udp6').write_text('0: 00000000000000000000000000000001:C15D '
                                           '00000000000000000000000000000000:0000 07 '
                                           '0:0 00:0 0 0 0 12345\n')
                firmware = Path('/tmp/moi3-hmi-probe/root')
                result = subprocess.run(
                    ['qemu-aarch64-static', '-L', str(firmware), str(firmware/'lib64/ld-linux-aarch64.so.1'),
                     '--library-path', str(firmware/'lib64'), os.environ['CARPLAY_HANDOVER_PROBE'], mode, packet],
                    env=dict(os.environ, MOI3_HANDOVER_PROC=work,
                             MOI3_HANDOVER_RSI_PORT=str(rsi.server_port),
                             MOI3_HANDOVER_LOG_PORT=str(trace.server_address[1])),
                    capture_output=True, text=True, timeout=16)
                return result, rsi.linked, rsi.mutations
            finally:
                rsi.shutdown()
                trace.shutdown()

    def test_raw_trace_listener_with_native_rtp_can_park(self):
        result, linked, changes = self.check_route('park', 'native')
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn('journal 49501', result.stdout)
        self.assertFalse(linked)
        self.assertEqual(changes, [(SURFACE, {'streamParameters': {}})])

    def test_unverified_video_cannot_park(self):
        for packet in ('foreign-port', 'foreign-host', 'audio', 'truncated'):
            with self.subTest(packet=packet):
                result, linked, changes = self.check_route('park', packet)
                self.assertEqual(result.returncode, 1, (result.stdout, result.stderr))
                self.assertNotIn('journal', result.stdout)
                self.assertTrue(linked)
                self.assertEqual(changes, [])

    def test_raw_trace_listener_with_native_rtp_can_restore(self):
        result, linked, changes = self.check_route('restore', 'native')
        self.assertEqual(result.returncode, 0, (result.stdout, result.stderr))
        self.assertTrue(linked)
        self.assertEqual(changes, [(SURFACE, {'streamParameters': STREAM})])

    def test_missing_native_video_keeps_restore_unconfirmed(self):
        result, linked, changes = self.check_route('restore', 'foreign-port')
        self.assertEqual(result.returncode, 1, (result.stdout, result.stderr))
        self.assertTrue(linked)
        self.assertEqual(changes[0], (SURFACE, {'streamParameters': STREAM}))
