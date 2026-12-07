"""Exercise real HTTP workflows against the disposable CI container only."""
import http.client
from html.parser import HTMLParser
from http.cookies import SimpleCookie
import os
import sys
from urllib.parse import urlencode


class CsrfParser(HTMLParser):
    token = None

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "input" and attrs.get("name") == "_csrf":
            self.token = attrs.get("value")
        elif tag == "meta" and attrs.get("name") == "_csrf":
            self.token = attrs.get("content")


class Client:
    def __init__(self):
        self.port = int(os.environ["SMOKE_HTTP_PORT"])
        self.cookies = {}

    def request(self, method, path, body=None, content_type=None, expected=(200,), extra_headers=None):
        headers = {"X-Forwarded-Proto": "https", "X-Forwarded-Host": "localhost"}
        if self.cookies:
            headers["Cookie"] = "; ".join(f"{k}={v}" for k, v in self.cookies.items())
        if content_type:
            headers["Content-Type"] = content_type
        if extra_headers:
            headers.update(extra_headers)
        connection = http.client.HTTPConnection("127.0.0.1", self.port, timeout=120)
        try:
            connection.request(method, path, body=body, headers=headers)
            response = connection.getresponse()
            data = response.read()
            for name, value in response.getheaders():
                if name.lower() == "set-cookie":
                    parsed = SimpleCookie()
                    parsed.load(value)
                    for key, morsel in parsed.items():
                        self.cookies[key] = morsel.value
            if response.status not in expected:
                raise AssertionError(f"{method} {path}: expected {expected}, got {response.status}")
            return data, response.getheader("Location")
        finally:
            connection.close()

    def csrf(self, path):
        body, _ = self.request("GET", path)
        parser = CsrfParser()
        parser.feed(body.decode("utf-8"))
        if not parser.token:
            raise AssertionError(f"CSRF token missing on {path}")
        return parser.token

    def post(self, path, fields, expected=(200,)):
        return self.request("POST", path, urlencode(fields), "application/x-www-form-urlencoded", expected)


def login(client):
    _, location = client.post("/login", {
        "_csrf": client.csrf("/login"),
        "username": os.environ["SMOKE_USERNAME"],
        "password": os.environ["SMOKE_PASSWORD"],
    }, expected=(302, 303))
    if not location or "/login" in location:
        raise AssertionError("Synthetic administrator login failed")
    client.request("GET", "/")
    print("Authenticated dashboard loaded")


def upload(client, dtype, csv):
    boundary = "frwss-smoke-boundary"
    csrf = client.csrf("/ingestion/upload")
    parts = [
        f'--{boundary}\r\nContent-Disposition: form-data; name="_csrf"\r\n\r\n{csrf}\r\n',
        f'--{boundary}\r\nContent-Disposition: form-data; name="dataType"\r\n\r\n{dtype}\r\n',
        f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="synthetic.csv"\r\nContent-Type: text/csv\r\n\r\n{csv}\r\n',
        f'--{boundary}--\r\n',
    ]
    client.request("POST", "/ingestion/preview", "".join(parts), f"multipart/form-data; boundary={boundary}",
                   extra_headers={"X-CSRF-TOKEN": csrf})
    client.post("/ingestion/save", {"_csrf": csrf}, expected=(302, 303))
    print(f"Submitted synthetic {dtype} preview and save")


def verify_audit(client):
    body, _ = client.request("GET", "/audit/verify-detailed")
    if not body.decode("utf-8").startswith("Audit chain is valid"):
        raise AssertionError("Audit chain verification failed")
    print("Audit chain verified")


def verify_demo():
    guest = Client()
    _, location = guest.post("/demo/login", {"_csrf": guest.csrf("/login")}, expected=(302, 303))
    if not location or "/login" in location:
        raise AssertionError("Demo login did not succeed")
    dashboard, _ = guest.request("GET", "/")
    if b"Demo environment:" not in dashboard:
        raise AssertionError("Demo indicator not present")
    guest.request("GET", "/audit/logs")
    guest.request("GET", "/admin/dashboard")
    for path in ("/admin/users", "/admin/tax-configurations"):
        page, _ = guest.request("GET", path)
        if b"View only" not in page:
            raise AssertionError(f"Read-only indicator missing on {path}")
        guest.request("GET", path + "/create", expected=(403,))
        guest.post(path + "/create", {"_csrf": guest.csrf(path)}, expected=(403,))
    guest.request("POST", "/api/webhooks/payment", "{}", "application/json", expected=(403,),
                  extra_headers={"X-CSRF-TOKEN": guest.csrf("/")})
    print("Demo one-click login, audit viewing and protected-route denial verified")


def main():
    client = Client()
    login(client)
    if "--verify-only" in sys.argv:
        verify_audit(client)
        verify_demo()
        return
    receipts = "receipt_id,reference_no,payer_name,amount,receipt_date,entered_by\n"
    accounting = "record_id,reference_no,module,amount,record_date,entered_by\n"
    for i in range(100):
        receipts += f"CI-R-{i},CI-SMOKE-{i},Synthetic Payer,100.00,2026-01-02,ci-smoke-admin\n"
        accounting += f"CI-A-{i},CI-SMOKE-{i},RECEIPT,100.00,2026-01-02,ci-smoke-admin\n"
    upload(client, "RECEIPT", receipts)
    upload(client, "ACCOUNTING", accounting)
    # The existing exact-reconciliation endpoint processes ten records per run.
    csrf = client.csrf("/reconciliation")
    for _ in range(10):
        client.post("/reconciliation/run-exact", {"_csrf": csrf}, expected=(302, 303))
    print("Ten exact reconciliation batches submitted")
    for kind, signature in (("PDF", b"%PDF"), ("EXCEL", b"PK")):
        client.post("/reports/generate", {"_csrf": client.csrf("/reports"), "reportType": kind})
        body, _ = client.request("GET", "/reports/download")
        if not body.startswith(signature):
            raise AssertionError(f"{kind} export has an invalid file signature")
        print(f"{kind} export downloaded: {len(body)} bytes")
    verify_audit(client)
    verify_demo()


if __name__ == "__main__":
    main()
