#ifndef MAP_SOURCES_H
#define MAP_SOURCES_H
#include <sys/stat.h>
#include <fcntl.h>
#include <unistd.h>
#include <errno.h>
#include <string.h>
#ifndef CLUSTER_MAP_SOURCES_NAME
#define CLUSTER_MAP_SOURCES_NAME "map-sources.ini"
#endif
struct map_sources {int cluster,tile;};
/* Separate from the receiver's immutable 15-field connection snapshot. */
static inline int map_sources_parse(char *text,struct map_sources *out){
 struct map_sources next={1,0};unsigned seen=0;char *p=text;
 while(*p){char *line=p;while(*p&&*p!='\n')p++;if(*p)*p++=0;
  char *comment=strpbrk(line,"#;");if(comment)*comment=0;
  while(*line==' '||*line=='\t'||*line=='\r')line++;
  char *end=line+strlen(line);while(end>line&&(end[-1]==' '||end[-1]=='\t'||end[-1]=='\r'))*--end=0;
  if(!*line)continue;
  char *equal=strchr(line,'=');if(!equal||strchr(equal+1,'='))return -1;*equal++=0;
  end=line+strlen(line);while(end>line&&(end[-1]==' '||end[-1]=='\t'||end[-1]=='\r'))*--end=0;
  while(*equal==' '||*equal=='\t'||*equal=='\r')equal++;
  int at=!strcmp(line,"cluster")?0:!strcmp(line,"navigation_tile")?1:-1;
  int value=!strcmp(equal,"android_auto")?1:!strcmp(equal,"native_navigation")?0:-1;
  if(at<0||value<0||(seen&(1u<<at)))return -1;
  seen|=1u<<at;if(at)next.tile=value;else next.cluster=value;
 }
 if(seen!=3)return -1;
 *out=next;return 0;
}
/* Returns 1 for absent file, -1 for invalid/unreadable; output unchanged. */
static inline int map_sources_read(int directory,struct map_sources *out){
 int fd=openat(directory,CLUSTER_MAP_SOURCES_NAME,O_RDONLY|O_NOFOLLOW|O_NONBLOCK|O_CLOEXEC);if(fd<0)return errno==ENOENT?1:-1;
 char text[513];size_t used=0;struct stat st;int rc=-1;
 if(fstat(fd,&st)||!S_ISREG(st.st_mode)||st.st_size>512)goto done;
 while(used<sizeof(text)){ssize_t n=read(fd,text+used,sizeof(text)-used);if(n<0){if(errno==EINTR)continue;goto done;}if(!n)break;used+=(size_t)n;}
 if(used>512||memchr(text,0,used))goto done;
 for(size_t i=0;i<used;i++)if((unsigned char)text[i]>127)goto done;
 text[used]=0;rc=map_sources_parse(text,out);
done:close(fd);return rc;
}
#endif
