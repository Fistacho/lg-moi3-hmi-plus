#ifndef CLUSTER_LIVE_SETTINGS_H
#define CLUSTER_LIVE_SETTINGS_H
#include "cluster_config.h"
#include "map_sources.h"
#include <sys/inotify.h>
#include <sys/stat.h>
#include <fcntl.h>
#include <unistd.h>
#include <pthread.h>
#include <stdatomic.h>
#include <errno.h>
#include <string.h>
#include <stdio.h>
#ifndef CLUSTER_HMI_SETTINGS_DIR
#define CLUSTER_HMI_SETTINGS_DIR "/vw/moi3-hmi-trial"
#endif
#ifndef CLUSTER_HMI_SETTINGS_NAME
#define CLUSTER_HMI_SETTINGS_NAME "cluster-map.ini"
#endif
#define CLUSTER_RESTART_NAME "cluster-map.restart"
static inline int cluster_restart_read(int directory,char id[33]){
 int fd=openat(directory,CLUSTER_RESTART_NAME,O_RDONLY|O_NOFOLLOW|O_NONBLOCK|O_CLOEXEC);if(fd<0)return errno==ENOENT?1:-1;
 struct stat st;char bytes[35];int rc=-1;ssize_t count;
 if(fstat(fd,&st)||!S_ISREG(st.st_mode)||st.st_size<1||st.st_size>33)goto done;
 do{count=read(fd,bytes,sizeof(bytes));}while(count<0&&errno==EINTR);
 if(count<1||count>33)goto done;
 if(bytes[count-1]=='\n')count--;
 if(count<1||count>32)goto done;
 for(ssize_t i=0;i<count;i++)if(!((bytes[i]>='0'&&bytes[i]<='9')||(bytes[i]>='a'&&bytes[i]<='f')))goto done;
 memset(id,0,33);memcpy(id,bytes,(size_t)count);rc=0;
done:close(fd);return rc;
}
/* Phone-advertised fields stay frozen; renderer, diagnostics and guard policy are local. */
static inline struct cluster_config cluster_live_merge(struct cluster_config active,const struct cluster_config *desired){
 active.offset_x=desired->offset_x;active.offset_y=desired->offset_y;
 active.margin_top=desired->margin_top;active.margin_bottom=desired->margin_bottom;
 active.margin_left=desired->margin_left;active.margin_right=desired->margin_right;
 active.preserve_aspect_ratio=desired->preserve_aspect_ratio;
 active.log_level=desired->log_level;active.frame_dump_enabled=desired->frame_dump_enabled;
 active.stall_timeout_seconds=desired->stall_timeout_seconds;active.restore_native_on_stop=desired->restore_native_on_stop;
 return active;
}
static inline int cluster_live_read(int directory,const char *name,struct cluster_config *out){
 int fd=openat(directory,name,O_RDONLY|O_NOFOLLOW|O_NONBLOCK|O_CLOEXEC);if(fd<0)return errno==ENOENT?1:-1;
 struct stat st;char bytes[1024];int rc=-1;size_t used=0;
 if(fstat(fd,&st)||!S_ISREG(st.st_mode)||st.st_size>1023)goto done;
 while(used<sizeof(bytes)){ssize_t n=read(fd,bytes+used,sizeof(bytes)-used);if(n<0){if(errno==EINTR)continue;goto done;}if(!n)break;used+=(size_t)n;}
 if(used>1023||memchr(bytes,0,used))goto done;
 bytes[used]=0;
 struct cluster_config next=cluster_config_defaults(1);if(cluster_config_parse(bytes,&next))goto done;
 *out=next;rc=0;
done:close(fd);return rc;
}
struct cluster_settings_watch {
 int fd,directory,started;pthread_t thread;atomic_int pending,routing_pending,restart_pending;
 void (*wake)(void *);void *context;const char *name;unsigned reloads;
};
static void *cluster_settings_events(void *pointer){
 struct cluster_settings_watch *watch=pointer;
 union {struct inotify_event alignment;char bytes[4096];} events;
 for(;;){ssize_t n=read(watch->fd,events.bytes,sizeof(events.bytes));if(n<0){if(errno==EINTR)continue;break;}
  if(!n)break;
  int changed=0,routing=0,restart=0;
  for(size_t at=0;at+sizeof(struct inotify_event)<=(size_t)n;){
   struct inotify_event *event=(struct inotify_event *)(events.bytes+at);
   if(at+sizeof(*event)+event->len>(size_t)n)break;
   if(event->mask&IN_Q_OVERFLOW)changed=routing=1;
   if(event->len&&memchr(event->name,0,event->len)&&!strcmp(event->name,watch->name)&&
      (event->mask&(IN_MOVED_TO|IN_CLOSE_WRITE)))changed=1;
   if(event->len&&memchr(event->name,0,event->len)&&!strcmp(event->name,CLUSTER_MAP_SOURCES_NAME)&&
      (event->mask&(IN_MOVED_TO|IN_CLOSE_WRITE)))routing=1;
   if(event->len&&memchr(event->name,0,event->len)&&!strcmp(event->name,CLUSTER_RESTART_NAME)&&
      (event->mask&(IN_MOVED_TO|IN_CLOSE_WRITE)))restart=1;
   if(event->mask&(IN_IGNORED|IN_DELETE_SELF|IN_MOVE_SELF)){fprintf(stderr,"LIVE_SETTINGS_WATCH_LOST retaining last valid settings\n");return NULL;}
   at+=sizeof(*event)+event->len;
  }
  if(changed)atomic_store(&watch->pending,1);
  if(routing)atomic_store(&watch->routing_pending,1);
  if(restart)atomic_store(&watch->restart_pending,1);
  if((changed||routing||restart)&&watch->wake)watch->wake(watch->context);
 }
 return NULL;
}
static inline int cluster_settings_watch_start(struct cluster_settings_watch *watch,const char *directory,const char *name,void (*wake)(void *),void *context){
 memset(watch,0,sizeof(*watch));watch->fd=watch->directory=-1;watch->name=name;watch->wake=wake;watch->context=context;
 watch->directory=open(directory,O_RDONLY|O_DIRECTORY|O_NOFOLLOW|O_CLOEXEC);if(watch->directory<0)return -1;
 watch->fd=inotify_init1(IN_CLOEXEC);if(watch->fd<0)goto fail;
 if(inotify_add_watch(watch->fd,directory,IN_MOVED_TO|IN_CLOSE_WRITE|IN_DELETE_SELF|IN_MOVE_SELF|IN_ONLYDIR|IN_DONT_FOLLOW)<0)goto fail;
 atomic_init(&watch->pending,1); /* One startup read closes the register/save race. */
 atomic_init(&watch->routing_pending,1);
 atomic_init(&watch->restart_pending,0); /* Do not replay a previous boot's action. */
 if(pthread_create(&watch->thread,NULL,cluster_settings_events,watch))goto fail;
 watch->started=1;return 0;
fail:if(watch->fd>=0)close(watch->fd);close(watch->directory);watch->fd=watch->directory=-1;return -1;
}
/* Idle calls do not stat/open/read any file. Only an actual notification parses the latest save. */
static inline int cluster_settings_watch_take(struct cluster_settings_watch *watch,struct cluster_config *out){
 if(!watch->started||!atomic_exchange(&watch->pending,0))return 0;
 watch->reloads++;int rc=cluster_live_read(watch->directory,watch->name,out);return rc==0?1:rc==1?0:-1;
}
static inline void cluster_settings_watch_stop(struct cluster_settings_watch *watch){
 if(watch->started){pthread_cancel(watch->thread);pthread_join(watch->thread,NULL);watch->started=0;}
 if(watch->fd>=0)close(watch->fd);
 if(watch->directory>=0)close(watch->directory);
 watch->fd=watch->directory=-1;
}
#endif
