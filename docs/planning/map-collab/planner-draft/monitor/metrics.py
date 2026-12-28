from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

class Metrics(BaseHTTPRequestHandler):
    def do_GET(self):
        with Path('/lab/current.csv').open('rb') as f:
            f.seek(max(0,f.seek(0,2)-512))
            rows=f.read().decode().splitlines()
        values=next((row.split(',') for row in reversed(rows) if row.count(',')==5 and row[0].isdigit() and row[-1].isdigit()),None)
        self.send_response(200)
        self.send_header("Content-Type", "text/plain; version=0.0.4")
        self.end_headers()
        if values:
            for key,value in zip(['timestamp','active','waiting','pending','oldest_ms','published'],values):
                self.wfile.write(f'planner_{key} {float(value)}\n'.encode())
HTTPServer(('',8000),Metrics).serve_forever()
