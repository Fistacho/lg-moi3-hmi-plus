/* Bounded cumulative-ACK window for local video datagrams. No OS/thread calls.
 * Storage and per-callback work are bounded; never conceal a missing video AU. */
#ifndef MOI3_CLUSTER_RELIABLE_H
#define MOI3_CLUSTER_RELIABLE_H
#define CLUSTER_RELIABLE_MAGIC 0x324c434dU
#define CLUSTER_ACK_MAGIC 0x314b434dU
#define CLUSTER_WINDOW_BYTES (8U*1024U*1024U)
#define CLUSTER_WINDOW_RECORDS 1024U
#define CLUSTER_INFLIGHT_RECORDS 8U
struct cluster_live_header {unsigned magic,kind,size,generation,session,sequence;unsigned long long timestamp;};
struct cluster_ack {unsigned magic,generation,session,next,retry;};
struct cluster_window_record {struct cluster_live_header header;unsigned position;};
struct cluster_window {
 unsigned first,count,cursor,used,write_position,highest_sent,has_sent;
 unsigned long long last_retry_ms;
 unsigned ack_seen,ack_good,ack_bad_peer,ack_bad_value,recv_errno,send_errno,send_errors;
 struct cluster_window_record records[CLUSTER_WINDOW_RECORDS];
 unsigned char bytes[CLUSTER_WINDOW_BYTES];
};
static inline void cluster_window_reset(struct cluster_window *w){
 w->first=w->count=w->cursor=w->used=w->write_position=0;
 w->highest_sent=w->has_sent=0;
 w->last_retry_ms=0;
}
static inline struct cluster_window_record *cluster_window_at(struct cluster_window *w,unsigned index){
 return &w->records[(w->first+index)%CLUSTER_WINDOW_RECORDS];
}
static inline void cluster_window_copy(unsigned char *to,const unsigned char *from,unsigned size){
 struct word {unsigned long long value;} __attribute__((packed,may_alias));
 while(size>=8){((struct word*)to)->value=((const struct word*)from)->value;to+=8;from+=8;size-=8;}
 while(size--)*to++=*from++;
}
static inline int cluster_window_put(struct cluster_window *w,const struct cluster_live_header *h,const unsigned char *data){
 if(h->size>1048576U||w->count==CLUSTER_WINDOW_RECORDS||h->size>CLUSTER_WINDOW_BYTES-w->used)return -1;
 struct cluster_window_record *r=cluster_window_at(w,w->count++);r->header=*h;r->position=w->write_position;
 unsigned first=CLUSTER_WINDOW_BYTES-r->position;if(first>h->size)first=h->size;
 cluster_window_copy(w->bytes+r->position,data,first);
 if(h->size>first)cluster_window_copy(w->bytes,data+first,h->size-first);
 w->write_position=(w->write_position+h->size)%CLUSTER_WINDOW_BYTES;w->used+=h->size;return 0;
}
static inline int cluster_window_ack(struct cluster_window *w,const struct cluster_ack *ack){
 if(ack->magic!=CLUSTER_ACK_MAGIC||ack->retry>1||!w->count||!w->has_sent)return -1;
 struct cluster_window_record *head=cluster_window_at(w,0);
 if(ack->generation!=head->header.generation||ack->next<head->header.sequence||ack->next>w->highest_sent+1)return -1;
 unsigned n=0;
 while(n<w->count&&cluster_window_at(w,n)->header.sequence<ack->next)n++;
 if(n&&cluster_window_at(w,n-1)->header.session!=ack->session)return -1;
 if(!n&&head->header.session!=ack->session)return -1;
 for(unsigned i=0;i<n;i++)w->used-=cluster_window_at(w,i)->header.size;
 w->first=(w->first+n)%CLUSTER_WINDOW_RECORDS;w->count-=n;w->cursor=w->cursor>n?w->cursor-n:0;
 if(ack->retry)w->cursor=0;
 return 0;
}
#endif
