"""A tiny local echo server for the demo requests: `python3 server.py [port]` (default 8765).

Every request gets back a JSON description of itself (method, path, headers, the JSON body it sent) plus
`"id": 42`, with 201 for POST and 200 otherwise. `/status/<code>` answers with that status and no body.
Listens on 127.0.0.1 only.
"""
import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


class Echo(BaseHTTPRequestHandler):
    def _reply(self):
        n = int(self.headers.get('Content-Length') or 0)
        body = self.rfile.read(n).decode('utf-8', 'replace') if n else ''
        if self.path.startswith('/status/'):
            self.send_response(int(self.path.split('/')[2]))
            self.end_headers()
            return
        try:
            sent = json.loads(body) if body else None
        except ValueError:
            sent = body
        out = json.dumps({'method': self.command, 'path': self.path, 'headers': dict(self.headers.items()),
                          'json': sent, 'id': 42}, indent=2).encode()
        self.send_response(201 if self.command == 'POST' else 200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(out)))
        self.end_headers()
        self.wfile.write(out)

    do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = _reply

    def log_message(self, *args):
        pass


if __name__ == '__main__':
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8765
    print(f'Echo server on http://127.0.0.1:{port}', flush=True)
    ThreadingHTTPServer(('127.0.0.1', port), Echo).serve_forever()
