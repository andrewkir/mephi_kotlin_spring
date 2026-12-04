import concurrent.futures
import datetime as dt
import json
import os
import time
import urllib.error
import urllib.request
import uuid

BASE = os.environ.get("BASE_URL", "http://localhost:8080").rstrip("/")


def request(method, path, body=None, token=None):
    headers = {"Content-Type": "application/json", "X-Request-Id": str(uuid.uuid4()), "Idempotency-Key": str(uuid.uuid4())}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(
        BASE + path, data=json.dumps(body).encode() if body is not None else None,
        headers=headers, method=method,
    )
    try:
        with urllib.request.urlopen(req, timeout=30) as res:
            data = res.read()
            return res.status, json.loads(data) if data else None
    except urllib.error.HTTPError as err:
        data = err.read()
        return err.code, json.loads(data) if data else None


def main():
    for _ in range(120):
        try:
            status, auth = request("POST", "/user/auth", {"username": "alice", "password": "User12345!"})
            if status == 200:
                break
        except (urllib.error.URLError, ConnectionError):
            pass
        time.sleep(1)
    else:
        raise RuntimeError("Gateway/Booking did not become ready; inspect .run logs")
    token = auth["token"]
    for _ in range(90):
        status, _ = request("GET", "/api/hotels", token=token)
        if status == 200:
            break
        assert status == 503, status
        time.sleep(1)
    else:
        raise RuntimeError("Gateway did not discover Hotel; inspect .run logs")
    assert request("GET", "/api/hotels")[0] == 401
    status, auth = request("POST", "/user/auth", {"username": "admin", "password": "Admin12345!"})
    assert status == 200
    admin = auth["token"]
    assert request("POST", "/api/hotels", {"name": "Blocked", "address": "X"}, token)[0] == 403
    assert request("POST", "/api/rooms/1/release", {"bookingId": str(uuid.uuid4())}, admin)[0] == 403
    start = dt.date.today() + dt.timedelta(days=30)
    end = start + dt.timedelta(days=2)
    status, rooms = request("GET", f"/api/rooms/recommend?startDate={start}&endDate={end}", token=token)
    assert status == 200 and rooms, (status, rooms)
    assert rooms == sorted(rooms, key=lambda room: (room["timesBooked"], room["id"]))
    room_id = rooms[0]["id"]

    def book(request_id=None, auto=False):
        return request("POST", "/api/bookings", {
            "requestId": request_id or str(uuid.uuid4()), "startDate": str(start),
            "endDate": str(end), "autoSelect": auto, "roomId": room_id,
        }, token)

    # Gateway and Booking keep separate discovery caches. A successful login
    # does not yet guarantee that Booking has discovered Hotel.
    for _ in range(90):
        status, probe = book()
        if status == 201 and probe["status"] == "CONFIRMED":
            status, cancelled = request("DELETE", "/api/bookings/" + probe["id"], token=token)
            assert status == 200 and not cancelled["compensationNeeded"], cancelled
            break
        assert status in (409, 503), (status, probe)
        time.sleep(1)
    else:
        raise RuntimeError("Booking did not discover Hotel; inspect .run logs")

    confirmed = []
    try:
        with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
            results = list(pool.map(lambda _: book(), range(8)))
        winners = [body for status, body in results if status == 201 and body["status"] == "CONFIRMED"]
        confirmed.extend(winners)
        assert len(winners) == 1, results
        assert sum(status == 409 for status, _ in results) == 7, results
        winner = winners[0]
        status, replay = book(winner["requestId"])
        assert status == 201 and replay["id"] == winner["id"]
        status, bob = request("POST", "/user/auth", {"username": "bob", "password": "User12345!"})
        assert status == 200
        assert request("GET", "/api/bookings/" + winner["id"], token=bob["token"])[0] == 404
        for _ in range(min(2, len(rooms) - 1)):
            status, auto = book(auto=True)
            assert status == 201 and auto["status"] == "CONFIRMED", (status, auto)
            confirmed.append(auto)
        assert len({item["roomId"] for item in confirmed}) == len(confirmed)
        status, stats = request("GET", f"/api/rooms/statistics?startDate={start}&endDate={end}", token=admin)
        assert status == 200 and any(item["occupancyPercent"] == 100.0 for item in stats)
        print("PASS: JWT/roles, discovery, internal routes, concurrent conflict, idempotency, ownership, auto selection, statistics")
    finally:
        for booking in confirmed:
            status, cancelled = request("DELETE", "/api/bookings/" + booking["id"], token=token)
            assert status == 200 and cancelled["status"] == "CANCELLED" and not cancelled["compensationNeeded"]
        print("PASS: cancellation and compensation")


if __name__ == "__main__":
    main()
