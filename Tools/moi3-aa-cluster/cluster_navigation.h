#ifndef MOI3_CLUSTER_NAVIGATION_H
#define MOI3_CLUSTER_NAVIGATION_H

#include <stdint.h>

#define CLUSTER_NAV_INPUT "/tmp/moi3-aa-cluster/navigation.in"
#define CLUSTER_NAV_STATE "/tmp/moi3-aa-cluster-navigation.state"
#define CLUSTER_NAV_MAGIC UINT32_C(0x314e4141)
#define CLUSTER_NAV_UNKNOWN UINT32_MAX
#define CLUSTER_NAV_MAX_AGE_MS 120000
#define CLUSTER_NAV_MAX_SECONDS 604800
#define CLUSTER_NAV_MAX_LANES 8

struct cluster_nav_lane {
    uint16_t directions;
    uint16_t recommended;
};

/* Fixed little-endian layout shared with NavTileGuidance. Both consumers treat
 * an absent, invalid or expired snapshot as idle. Timestamps use CLOCK_REALTIME. */
struct cluster_navigation {
    uint64_t sampled_ms;
    uint64_t estimate_ms;
    uint32_t magic;
    uint32_t active;
    uint32_t remaining_seconds;
    uint32_t destination_meters;
    uint32_t step_meters;
    uint32_t maneuver;
    uint16_t lane_count;
    uint16_t generation;
    char eta[12];
    struct cluster_nav_lane lanes[CLUSTER_NAV_MAX_LANES];
};

_Static_assert(sizeof(struct cluster_navigation) == 88, "navigation snapshot ABI");

static inline void cluster_nav_reset(struct cluster_navigation *nav)
{
    *nav = (struct cluster_navigation){0};
    nav->magic = CLUSTER_NAV_MAGIC;
    nav->remaining_seconds = nav->destination_meters = nav->step_meters = CLUSTER_NAV_UNKNOWN;
}

static inline int cluster_nav_fresh(const struct cluster_navigation *nav, uint64_t now_ms)
{
    return nav->magic == CLUSTER_NAV_MAGIC && nav->active == 1 && nav->sampled_ms &&
           nav->sampled_ms <= now_ms && now_ms - nav->sampled_ms < CLUSTER_NAV_MAX_AGE_MS &&
           nav->lane_count <= CLUSTER_NAV_MAX_LANES;
}

#endif
