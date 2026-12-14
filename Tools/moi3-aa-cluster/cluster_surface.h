#ifndef CLUSTER_SURFACE_H
#define CLUSTER_SURFACE_H
#include <stddef.h>
#include <stdint.h>
#include "cluster_config.h"
/* All calls must run on the same thread as the EGL context. */
int cluster_surface_open(uint32_t surface_id);
int cluster_surface_set_config(const struct cluster_config *config);
int cluster_surface_frame(const unsigned char *nv12, size_t bytes,
                          unsigned width, unsigned height,
                          unsigned stride, unsigned slice_height);
/* Re-present cached GPU textures without waiting for another phone frame. */
int cluster_surface_redraw(void);
/* Recreate the presentation target while retaining decoder and GPU textures. */
int cluster_surface_restart(void);
void cluster_surface_close(void);
#endif
