#!/usr/bin/env python
"""Publish Android Auto destination status through the stock CarIF router."""
from __future__ import print_function

import datetime
import json
import os
import re
import signal
import stat
import struct
import subprocess
import sys
import tempfile
import time


BIN = '/lge/app_ro/bin/'
NAV = struct.Struct('<QQIIIIIIHH12s32x')
MAGIC = 0x314e4141
UNKNOWN = 0xffffffff
MAX_AGE_MS = 120000
MAX_SECONDS = 604800
MAX_METERS = 20000000
BAP_KILOMETERS = 0x01
BAP_MILES = 0x04
MILLIMETERS_PER_MILE = 1609344
KIPC_HEADER = b'\x04\x00\x00\x00\x32\x18\x03\x03\x00\x00\x00\x00'
DESTINATION = struct.Struct('<BI7B6x')
NO_TIME = (0xf0, 255, 255, 255, 255, 255)
CLEAR = DESTINATION.pack(255, UNKNOWN, 255, *NO_TIME)
REFRESH_SECONDS = 5


def read_file(path, limit):
    try:
        fd = os.open(path, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK)
        with os.fdopen(fd, 'rb') as f:
            if stat.S_ISREG(os.fstat(f.fileno()).st_mode):
                data = f.read(limit + 1)
                if len(data) <= limit:
                    return data
    except (IOError, OSError):
        pass
    return b''


def uptime():
    with open('/proc/uptime') as f:
        return float(f.read().split()[0])


def routed(base):
    fields = dict(re.findall(r'(\w+)=([^\s]+)',
                             read_file(os.path.join(base, 'guard.status'), 512).decode('ascii', 'replace')))
    try:
        return (fields['cluster_routed'] == '1' and
                0 <= uptime() - int(fields['uptime']) < 6)
    except (KeyError, ValueError):
        return False


def read_estimate(base, now_ms):
    data = read_file(os.path.join(base, 'navigation.in'), NAV.size)
    if len(data) != NAV.size:
        return None
    sampled, estimated, magic, active, seconds, meters, _, _, lanes, _, label = NAV.unpack(data)
    if magic != MAGIC or active != 1 or lanes > 8:
        return None
    if not (0 < estimated <= sampled <= now_ms and now_ms - estimated < MAX_AGE_MS):
        return None
    return estimated, seconds, meters, label.split(b'\x00', 1)[0].decode('ascii', 'replace')


def run(argv):
    # The target uses Python 2.7 and has no timeout command. Keep subprocess
    # waits out of the renderer and bound both their run time and result size.
    try:
        with tempfile.TemporaryFile() as output, open(os.devnull, 'rb') as empty:
            process = subprocess.Popen(argv, stdin=empty, stdout=output, stderr=output, close_fds=True)
            deadline = uptime() + 1.5
            while process.poll() is None and uptime() < deadline:
                time.sleep(0.02)
            if process.poll() is None:
                process.kill()
            if process.wait() == 0:
                output.seek(0)
                return output.read(65536).decode('utf-8', 'replace')
    except (IOError, OSError):
        pass
    return ''


def records(query, resource):
    result = query([BIN + 'rsi-send', 'get', resource]).strip()
    status, _, body = result.partition('\n')
    if status.strip() != 'status:200':
        return None
    try:
        response = json.loads(body)
        data = response['data']
        if response.get('status') == 'ok' and isinstance(data, list) and all(isinstance(x, dict) for x in data):
            return data
    except (ValueError, TypeError, KeyError):
        pass
    return None


def factory_idle(query):
    """An absent route on a complete factory context permits AA to publish."""
    native = records(query, '/guidance/drivingContexts')
    if native is None or len(native) != 1 or native[0].get('name') != 'car':
        return None
    route = native[0].get('activeRoute')
    if route is None:
        return True
    uri = route.get('uri') if isinstance(route, dict) else None
    if isinstance(uri, type(u'')) and uri.startswith('/routing/routes/'):
        return False
    return None


def vehicle_clock(query):
    """Read the same local wall clock used for factory guidance."""
    controls = records(query, '/time/valueControls') or []
    dates = [x['dateValue'] for x in controls if isinstance(x.get('dateValue'), type(u''))]
    clocks = [x['timeValue'] for x in controls if isinstance(x.get('timeValue'), type(u''))]
    if len(dates) == len(clocks) == 1:
        try:
            return datetime.datetime.strptime(dates[0] + 'T' + clocks[0][:8], '%Y-%m-%dT%H:%M:%S')
        except ValueError:
            pass
    return None


def vehicle_distance_unit(query):
    controls = records(query, '/unit/switchControls') or []
    units = {control.get('distanceUnitSwitchValue') for control in controls
             if control.get('distanceUnitSwitchValue') in ('km', 'miles')}
    if len(units) == 1:
        return units.pop()
    return None


def arrival_from_label(label, now):
    match = re.match(r'^(\d{1,2}):(\d\d)(?:\s*(AM|PM))?$', label.strip().upper())
    if not match:
        return None
    hour, minute = int(match.group(1)), int(match.group(2))
    period = match.group(3)
    if period:
        if not 1 <= hour <= 12:
            return None
        hour = hour % 12 + (12 if period == 'PM' else 0)
    if hour > 23 or minute > 59:
        return None
    arrival = now.replace(hour=hour, minute=minute, second=0, microsecond=0)
    if arrival < now.replace(second=0, microsecond=0):
        arrival += datetime.timedelta(days=1)
    return arrival


def destination(estimate, now_ms, now, show_remaining, distance_unit='km'):
    estimated, seconds, meters, label = estimate
    if meters > MAX_METERS:
        distance, unit = UNKNOWN, 255
    elif distance_unit == 'miles':
        # A statute mile is exactly 1,609,344 mm. The BAP value is in tenths.
        distance = (meters * 10000 + MILLIMETERS_PER_MILE // 2) // MILLIMETERS_PER_MILE
        unit = BAP_MILES
    else:
        distance = (meters + 50) // 100
        unit = BAP_KILOMETERS
    clock = NO_TIME
    if show_remaining:
        if seconds <= MAX_SECONDS:
            minutes = max(0, seconds - (now_ms - estimated) // 1000) // 60
            clock = (0x00, minutes % 60, minutes // 60, 255, 255, 255)
    elif now is not None:
        if seconds <= MAX_SECONDS:
            arrival = now + datetime.timedelta(milliseconds=max(0, estimated + seconds * 1000 - now_ms))
        else:
            # Resolve a time-only label against the clock at the estimate, so
            # a label that just elapsed doesn't silently move to tomorrow.
            at_estimate = now - datetime.timedelta(milliseconds=now_ms - estimated)
            arrival = arrival_from_label(label, at_estimate)
        if arrival and 2000 <= arrival.year <= 2099:
            clock = (0x10, arrival.minute, arrival.hour, arrival.day, arrival.month, arrival.year - 2000)
    if distance != UNKNOWN or clock != NO_TIME:
        return DESTINATION.pack(0, distance, unit, *clock)
    return None


def send(query, payload):
    message = ' '.join('0x%02x' % b for b in bytearray(KIPC_HEADER + payload))
    return 'kipc send ok' in query([BIN + 'ksend', '-s', '0x40', '-d', '0x10', '-b', message])


class Publisher(object):
    def __init__(self, query):
        self.query = query
        self.last = None
        self.sent_at = 0
        self.next_read = 0
        self.clock_sample = None
        self.show_remaining = False
        self.distance_unit = 'km'

    def update(self, snapshot, ticks):
        estimate = snapshot()
        if estimate is None and self.last is None:
            return
        if estimate is not None and ticks >= self.next_read:
            settings = records(self.query, '/navdata/settings') or []
            modes = {x.get('showTime') for x in settings if x.get('showTime') in ('arrival-time', 'remaining-time')}
            if len(modes) == 1:
                self.show_remaining = 'remaining-time' in modes
            distance_unit = vehicle_distance_unit(self.query)
            if distance_unit is not None:
                self.distance_unit = distance_unit
            if not self.show_remaining:
                clock = vehicle_clock(self.query)
                if clock is not None:
                    self.clock_sample = (clock, time.time())
            self.next_read = ticks + 15
        payload = self.payload(estimate)
        if payload == self.last and (payload is None or ticks - self.sent_at < REFRESH_SECONDS):
            return
        idle = factory_idle(self.query)
        if idle is False:
            self.last = None
            return
        if idle is None:
            return
        # The route can end or the surface can fall back while RSI is queried.
        payload = self.payload(snapshot())
        if payload is None and self.last is None:
            return
        if send(self.query, payload or CLEAR):
            if self.last is None or payload is None:
                print('BAP_DESTINATION_' + ('ACTIVE' if payload else 'CLEARED'))
            self.last = payload
            self.sent_at = ticks

    def payload(self, estimate):
        if estimate is None:
            return None
        current = time.time()
        clock = None
        if self.clock_sample is not None:
            value, observed = self.clock_sample
            age = current - observed
            if 0 <= age < 30:
                clock = value + datetime.timedelta(seconds=age)
        return destination(estimate, int(current * 1000), clock, self.show_remaining, self.distance_unit)


def main(base, guard_pid):
    stopped = [False]

    def stop(unused_signum, unused_frame):
        stopped[0] = True

    signal.signal(signal.SIGTERM, stop)
    signal.signal(signal.SIGHUP, stop)
    publisher = Publisher(run)

    def snapshot():
        if not stopped[0] and os.getppid() == guard_pid and routed(base):
            return read_estimate(base, int(time.time() * 1000))
        return None

    try:
        while not stopped[0] and os.getppid() == guard_pid:
            publisher.update(snapshot, uptime())
            time.sleep(0.5)
    finally:
        publisher.update(lambda: None, uptime())


if __name__ == '__main__':
    main(sys.argv[1], int(sys.argv[2]))
