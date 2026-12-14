#ifndef CLUSTER_VIDEO_GEOMETRY_H
#define CLUSTER_VIDEO_GEOMETRY_H
/* Separate build profile; the default Android Auto crop is unchanged. */
#ifdef CLUSTER_CARPLAY_INPUT
#define CLUSTER_CODED_HEIGHT 480U
#define CLUSTER_CROP_TOP 0U
#else
#define CLUSTER_CODED_HEIGHT 720U
#define CLUSTER_CROP_TOP 120U
#endif
#define CLUSTER_CROP_BOTTOM (CLUSTER_CROP_TOP+480U)
#endif
