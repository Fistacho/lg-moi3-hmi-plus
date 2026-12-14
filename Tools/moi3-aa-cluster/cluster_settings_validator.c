/* Canonicalize HMI-authored INI using the receiver's actual validation rules. */
#include <stdio.h>
#include <string.h>
#include "cluster_config.h"
int main(int argc,char **argv){
 if(argc!=2)return 2;
 FILE *file=fopen(argv[1],"rb");if(!file)return 2;
 char text[1024];size_t n=fread(text,1,sizeof(text),file);int bad=ferror(file);fclose(file);
 if(bad||n>=sizeof(text)||memchr(text,0,n))return 2;text[n]=0;
 struct cluster_config c=cluster_config_defaults(1);
 if(cluster_config_parse(text,&c))return 2;
 printf("[features]\nhide_turn_card=%s\ncontent_safe_area=%s\n\n[image]\noffset_x=%d\noffset_y=%d\nmargin_top=%d\nmargin_bottom=%d\nmargin_left=%d\nmargin_right=%d\npreserve_aspect_ratio=%s\ncontent_inset_top=%d\ncontent_inset_bottom=%d\n\n[guard]\nstall_timeout_seconds=%d\nrestore_native_on_stop=%s\n\n[diagnostics]\nlog_level=%s\nframe_dump_enabled=%s\n",
 c.hide_turn_card?"true":"false",c.content_safe_area?"true":"false",c.offset_x,c.offset_y,c.margin_top,c.margin_bottom,c.margin_left,c.margin_right,c.preserve_aspect_ratio?"true":"false",c.content_inset_top,c.content_inset_bottom,c.stall_timeout_seconds,c.restore_native_on_stop?"true":"false",c.log_level==0?"error":c.log_level==1?"info":"debug",c.frame_dump_enabled?"true":"false");
 return ferror(stdout)?2:0;
}
