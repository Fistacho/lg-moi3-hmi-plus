#ifndef CLUSTER_CONFIG_H
#define CLUSTER_CONFIG_H
#ifndef CLUSTER_CONFIG_PATH
#ifdef CLUSTER_CARPLAY_INPUT
#define CLUSTER_CONFIG_PATH "/tmp/moi3-aa-cluster/carplay.ini"
#else
#define CLUSTER_CONFIG_PATH "/tmp/moi3-aa-cluster/cluster.ini"
#endif
#endif
struct cluster_config { int hide_turn_card, content_safe_area, offset_x, offset_y;
    int content_inset_top, content_inset_bottom, stall_timeout_seconds;
    int restore_native_on_stop, log_level, frame_dump_enabled;
    int margin_top, margin_bottom, margin_left, margin_right, preserve_aspect_ratio; };
static inline struct cluster_config cluster_config_defaults(int hide) {
    struct cluster_config c={hide,1,0,0,120,120,10,1,1,0,0,0,0,0,1};
#ifdef CLUSTER_CARPLAY_INPUT
    c.content_inset_top=c.content_inset_bottom=0;
#endif
    return c;
}
static inline int cluster_config_valid(const struct cluster_config *c) {
    return (unsigned)c->hide_turn_card<=1 && (unsigned)c->content_safe_area<=1 &&
        c->offset_x>=-160 && c->offset_x<=160 && c->offset_y>=-120 && c->offset_y<=120 &&
        (unsigned)c->content_inset_top<=240 && (unsigned)c->content_inset_bottom<=240 &&
        c->stall_timeout_seconds>=2 && c->stall_timeout_seconds<=120 &&
        (unsigned)c->restore_native_on_stop<=1 && (unsigned)c->log_level<=2 &&
        (unsigned)c->frame_dump_enabled<=1 && (unsigned)c->margin_top<=479 &&
        (unsigned)c->margin_bottom<=479 && (unsigned)c->margin_left<=1279 &&
        (unsigned)c->margin_right<=1279 && (unsigned)c->preserve_aspect_ratio<=1 &&
        c->margin_left+c->margin_right<1280 && c->margin_top+c->margin_bottom<480;
}
static inline int config_equal(const char *a,const char *b) {
    while(*a && *a==*b){a++;b++;} return *a==*b;
}
/* Bounded, allocation-free parser shared by libc helper and freestanding hook.
 * Reject the whole update on unknown/duplicate keys, sections or bad values. */
static inline int cluster_config_parse(char *text,struct cluster_config *out) {
    struct cluster_config c=*out; unsigned seen=0; int section=0;
    char *p=text;
    while(*p){
        char *line=p;while(*p && *p!='\n')p++;
        if(*p)*p++=0;
        while(*line==' ' || *line=='\t' || *line=='\r')line++;
        char *end=line;while(*end && *end!='#' && *end!=';')end++;
        *end=0;while(end>line && (end[-1]==' ' || end[-1]=='\t' || end[-1]=='\r'))*--end=0;
        if(!*line)continue;
        if(config_equal(line,"[features]")){section=1;continue;}
        if(config_equal(line,"[image]")){section=2;continue;}
        if(config_equal(line,"[guard]")){section=3;continue;}
        if(config_equal(line,"[diagnostics]")){section=4;continue;}
        char *eq=line;while(*eq && *eq!='=')eq++;
        if(!*eq)return -1;
        *eq++=0;end=eq-1;while(end>line && (end[-1]==' ' || end[-1]=='\t'))*--end=0;
        while(*eq==' ' || *eq=='\t')eq++;
        unsigned bit=0;int *dest=0,limit=0,signed_value=0;
        if(section==1 && config_equal(line,"hide_turn_card")){bit=1;dest=&c.hide_turn_card;}
        if(section==1 && config_equal(line,"content_safe_area")){bit=2;dest=&c.content_safe_area;}
        if(section==2 && config_equal(line,"offset_x")){bit=4;dest=&c.offset_x;limit=160;signed_value=1;}
        if(section==2 && config_equal(line,"offset_y")){bit=8;dest=&c.offset_y;limit=120;signed_value=1;}
        if(section==2 && config_equal(line,"content_inset_top")){bit=16;dest=&c.content_inset_top;limit=240;}
        if(section==2 && config_equal(line,"content_inset_bottom")){bit=32;dest=&c.content_inset_bottom;limit=240;}
        if(section==3 && config_equal(line,"stall_timeout_seconds")){bit=64;dest=&c.stall_timeout_seconds;limit=120;}
        if(section==3 && config_equal(line,"restore_native_on_stop")){bit=128;dest=&c.restore_native_on_stop;}
        if(section==4 && config_equal(line,"log_level")){bit=256;dest=&c.log_level;}
        if(section==4 && config_equal(line,"frame_dump_enabled")){bit=512;dest=&c.frame_dump_enabled;}
        if(section==2 && config_equal(line,"margin_top")){bit=1024;dest=&c.margin_top;limit=479;}
        if(section==2 && config_equal(line,"margin_bottom")){bit=2048;dest=&c.margin_bottom;limit=479;}
        if(section==2 && config_equal(line,"margin_left")){bit=4096;dest=&c.margin_left;limit=1279;}
        if(section==2 && config_equal(line,"margin_right")){bit=8192;dest=&c.margin_right;limit=1279;}
        if(section==2 && config_equal(line,"preserve_aspect_ratio")){bit=16384;dest=&c.preserve_aspect_ratio;}
        if(!bit || (seen&bit))return -1;
        seen|=bit;
        if(bit==256){
            if(config_equal(eq,"error"))*dest=0;
            else if(config_equal(eq,"info"))*dest=1;
            else if(config_equal(eq,"debug"))*dest=2;
            else return -1;
        }else if(!limit){
            if(config_equal(eq,"true"))*dest=1;
            else if(config_equal(eq,"false"))*dest=0;
            else return -1;
        }else{
            int sign=1,value=0;if(*eq=='-'){if(!signed_value)return -1;sign=-1;eq++;}else if(*eq=='+')eq++;
            if(!*eq)return -1;
            while(*eq){if(*eq<'0' || *eq>'9')return -1;value=value*10+(*eq++-'0');if(value>limit)return -1;}
            *dest=sign*value;
        }
    }
    if(!cluster_config_valid(&c))return -1;
    *out=c;return 0;
}
#endif
