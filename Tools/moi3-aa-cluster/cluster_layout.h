#ifndef CLUSTER_LAYOUT_H
#define CLUSTER_LAYOUT_H
#include "cluster_config.h"
/* Destination pixels measured from the top left; source is the fixed1280x480 crop. */
struct cluster_rect {float x,y,width,height;};
static inline struct cluster_rect cluster_layout(const struct cluster_config *c) {
    float width=1280.f-c->margin_left-c->margin_right;
    float height=480.f-c->margin_top-c->margin_bottom;
    struct cluster_rect r={(float)c->margin_left,(float)c->margin_top,width,height};
    if(c->preserve_aspect_ratio){
        float scale=width/1280.f;
        if(height/480.f<scale)scale=height/480.f;
        r.width=1280.f*scale;r.height=480.f*scale;
        r.x+=(width-r.width)/2.f;r.y+=(height-r.height)/2.f;
    }
    r.x+=c->offset_x;r.y+=c->offset_y;
    return r;
}
#endif
