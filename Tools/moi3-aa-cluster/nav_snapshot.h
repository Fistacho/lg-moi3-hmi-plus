#ifndef MOI3_NAV_SNAPSHOT_H
#define MOI3_NAV_SNAPSHOT_H

#include "cluster_navigation.h"
#include "nav_translate.h"

/* The injected receiver is freestanding and must not emit libc calls. */
static inline void nav_snapshot_copy(struct cluster_navigation *target, const struct cluster_navigation *source)
{
    volatile unsigned char *out = (volatile unsigned char *)target;
    const unsigned char *in = (const unsigned char *)source;
    for (unsigned i = 0; i < sizeof(*target); i++) out[i] = in[i];
}

static inline int nav_lane(struct nav_slice input, struct cluster_nav_lane *lane)
{
    struct nav_field direction;
    int result;
    while ((result = nav_next(&input, &direction)) > 0) {
        if (direction.number != 1) continue;
        unsigned long long shape = 0, recommended = 0;
        if (direction.wire != 2 || nav_find(direction.bytes, 1, 0, 0, &shape) < 0 ||
            nav_find(direction.bytes, 2, 0, 0, &recommended) < 0 || recommended > 1) return -1;
        if (shape < 1 || shape > 9) continue;
        lane->directions |= 1u << shape;
        if (recommended) lane->recommended |= 1u << shape;
    }
    return result;
}

static inline int nav_snapshot_turn(struct nav_slice input, struct cluster_navigation *nav)
{
    struct nav_slice step = {0}, maneuver = {0};
    unsigned long long type = 0;
    if (nav_find(input, 1, 2, &step, 0) < 0 || nav_find(step, 1, 2, &maneuver, 0) < 0 ||
        nav_find(maneuver, 1, 0, 0, &type) < 0) return -1;
    uint32_t maneuver_type = type <= 50 ? (uint32_t)type : 0;
    if (nav->maneuver != maneuver_type) nav->step_meters = CLUSTER_NAV_UNKNOWN;
    nav->maneuver = maneuver_type;
    nav->lane_count = 0;
    struct nav_field entry;
    int result;
    while ((result = nav_next(&step, &entry)) > 0) {
        if (entry.number != 3) continue;
        if (entry.wire != 2) return -1;
        if (nav->lane_count == CLUSTER_NAV_MAX_LANES) {
            nav->lane_count = 0;
            return 0;
        }
        struct cluster_nav_lane lane = {0};
        if (nav_lane(entry.bytes, &lane) < 0) return -1;
        nav->lanes[nav->lane_count++] = lane;
    }
    return result;
}

static inline void nav_clock_label(struct nav_slice text, char label[12])
{
    for (unsigned i = 0; i < 12; i++) label[i] = 0;
    if (text.n < 4 || text.n > 8) return;
    unsigned colon = text.p[1] == ':' ? 1 : 2;
    if (text.n < colon + 3 || text.p[colon] != ':' ||
        text.p[colon+1] < '0' || text.p[colon+1] > '5' ||
        text.p[colon+2] < '0' || text.p[colon+2] > '9') return;
    unsigned hour = 0;
    for (unsigned i = 0; i < colon; i++) {
        if (text.p[i] < '0' || text.p[i] > '9') return;
        hour = hour * 10 + text.p[i] - '0';
    }
    unsigned end = colon + 3, suffix = end;
    if (suffix < text.n && text.p[suffix] == ' ') suffix++;
    int meridiem = 0;
    if (end < text.n) {
        if (text.n != suffix + 2 || hour < 1 || hour > 12) return;
        unsigned a = text.p[suffix] | 32, m = text.p[suffix+1] | 32;
        if ((a != 'a' && a != 'p') || m != 'm') return;
        meridiem = a == 'a' ? 'A' : 'P';
    } else if (hour > 23) return;
    for (unsigned i = 0; i < end; i++) label[i] = (char)text.p[i];
    if (meridiem) { label[end] = ' '; label[end+1] = (char)meridiem; label[end+2] = 'M'; }
}

static inline int nav_metric_distance(struct nav_slice parent, uint32_t *meters)
{
    struct nav_slice distance = {0}, text = {0};
    unsigned long long value = 0, unit = 0, display = 0;
    if (nav_find(parent, 1, 2, &distance, 0) < 0) return -1;
    int raw = nav_find(distance, 1, 0, 0, &value);
    if (raw < 0 || nav_find(distance, 2, 2, &text, 0) < 0 || nav_find(distance, 3, 0, 0, &unit) < 0) return -1;
    *meters = CLUSTER_NAV_UNKNOWN;
    if (!raw) {
        if (nav_display(text, (unsigned)unit, &display)) return 0;
        switch (unit) {
        case 1: value = display / 1000; break;
        case 2: case 3: value = display; break;
        case 4: case 5: value = display * 1609344 / 1000000; break;
        case 6: value = display * 3048 / 10000000; break;
        case 7: value = display * 9144 / 10000000; break;
        default: return 0;
        }
    }
    if (value <= 20000000) *meters = (uint32_t)value;
    return 0;
}

static inline int nav_snapshot_progress(struct nav_slice input, struct cluster_navigation *nav, uint64_t now)
{
    struct nav_slice step = {0}, destination = {0}, eta = {0};
    struct nav_field field;
    unsigned destinations = 0;
    int result;
    unsigned long long duration = 0;
    while ((result = nav_next(&input, &field)) > 0) {
        if (field.number != 1 && field.number != 2) continue;
        if (field.wire != 2) return -1;
        if (field.number == 1) step = field.bytes;
        else { destination = field.bytes; destinations++; }
    }
    if (result < 0 || nav_metric_distance(step, &nav->step_meters) < 0) return -1;
    /* Only a single destination can be used without guessing which stop the
     * phone means. In step-only updates retain the estimate until it expires. */
    if (!destinations) return 0;
    if (destinations != 1) destination = (struct nav_slice){0};
    int seconds = nav_find(destination, 3, 0, 0, &duration);
    if (seconds < 0 || nav_metric_distance(destination, &nav->destination_meters) < 0 ||
        nav_find(destination, 2, 2, &eta, 0) < 0) return -1;
    nav->remaining_seconds = seconds && duration <= CLUSTER_NAV_MAX_SECONDS ? (uint32_t)duration : CLUSTER_NAV_UNKNOWN;
    nav_clock_label(eta, nav->eta);
    nav->estimate_ms = now;
    return 0;
}

static inline int nav_snapshot_update(struct cluster_navigation *nav, unsigned id, struct nav_slice payload, uint64_t now)
{
    if (!now || payload.n > 8192) return 0;
    struct cluster_navigation next;
    nav_snapshot_copy(&next, nav);
    if (id == 0x8003) {
        unsigned long long state;
        /* 0 unavailable, 1 active, 2 inactive. 3 is rerouting: keep the current guidance
         * (destination, ETA, maneuver) until the new route replaces it. */
        if (nav_find(payload, 1, 0, 0, &state) != 1 || state > 2) return 0;
        cluster_nav_reset(&next);
        next.active = state == 1;
    } else {
        if (!next.active) return 0;
        if (id == 0x8006) {
            if (nav_snapshot_turn(payload, &next) < 0) return 0;
        } else if (id == 0x8007) {
            if (nav_snapshot_progress(payload, &next, now) < 0) return 0;
        } else return 0;
    }
    next.sampled_ms = now;
    nav_snapshot_copy(nav, &next);
    return 1;
}

#endif
