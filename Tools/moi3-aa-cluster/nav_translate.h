#ifndef MOI3_NAV_TRANSLATE_H
#define MOI3_NAV_TRANSLATE_H
/* Independent bounded wire adapter. Schema facts cross-checked against the exact
 * MOI3 protobuf serializer and open-android-auto navigation reference. */
struct nav_slice {const unsigned char *p;unsigned n;};
struct nav_output {unsigned char wire[512];unsigned size;};
static inline int nav_varint(struct nav_slice *s,unsigned long long *v){
 *v=0;for(unsigned i=0;i<10;i++){
  if(!s->n)return -1;unsigned b=*s->p++;s->n--;
  if(i==9 && b>1)return -1;
  *v|=(unsigned long long)(b&127)<<(7*i);if(!(b&128))return 0;
 }return -1;
}
struct nav_field { unsigned number, wire; struct nav_slice bytes; unsigned long long value; };
static inline int nav_next(struct nav_slice *input, struct nav_field *field)
{
 if(!input->n)return 0;
 unsigned long long tag,length;
 if(nav_varint(input,&tag) || !(tag>>3) || (tag>>3)>0x1fffffff)return -1;
 *field=(struct nav_field){(unsigned)(tag>>3),(unsigned)(tag&7),{0},0};
 switch(field->wire){
 case 0: return nav_varint(input,&field->value) ? -1 : 1;
 case 1: length=8;break;
 case 2: if(nav_varint(input,&length))return -1;break;
 case 5: length=4;break;
 default: return -1;
 }
 if(length>input->n)return -1;
 field->bytes=(struct nav_slice){input->p,(unsigned)length};
 input->p+=length;input->n-=(unsigned)length;
 return 1;
}
/* Scan entire message, validate all wire bounds; choose first repeated item. */
static inline int nav_find(struct nav_slice s,unsigned field,unsigned type,struct nav_slice *bytes,unsigned long long *value){
 int found=0, result;
 struct nav_field entry;
 while((result=nav_next(&s,&entry))>0){
  if(entry.number==field){if(entry.wire!=type)return -1;if(!found){if(bytes)*bytes=entry.bytes;if(value)*value=entry.value;found=1;}}
 }return result<0 ? -1 : found;
}
static inline void nav_put(struct nav_output *o,unsigned long long v){
 do{unsigned b=(unsigned)(v&127);v>>=7;o->wire[o->size++]=(unsigned char)(b|(v?128:0));}while(v);
}
static inline void nav_scalar(struct nav_output *o,unsigned field,unsigned v){nav_put(o,field*8);nav_put(o,v);}
static inline void nav_maneuver(unsigned modern,unsigned *event,unsigned *side){
 *event=0;*side=3;
 if(modern<=2){*event=modern;return;}
 if(modern>=5 && modern<=12){*event=3+(modern-5)/2;*side=(modern&1)?1:2;return;}
 if(modern>=13 && modern<=20){*event=7;*side=(modern&1)?1:2;return;}
 if(modern>=21 && modern<=24){*event=8;*side=(modern&1)?1:2;return;}
 if(modern>=25 && modern<=28){*event=modern<27?9:10;*side=(modern&1)?1:2;return;}
 if(modern==29){*event=10;return;}
 if(modern>=32 && modern<=35){*event=13;return;}
 if(modern==36){*event=14;return;}
 if(modern==37 || modern==38){*event=modern==37?16:17;return;}
 if(modern>=39 && modern<=42){*event=19;if(modern>=41)*side=modern==41?1:2;return;}
 if(modern>=43 && modern<=46){*event=(modern&1)?11:12;return;}
 if(modern>=47 && modern<=50){*event=modern<49?16:17;*side=(modern&1)?1:2;}
 /* KEEP_LEFT/RIGHT and unknown/new types have no exact verified legacy enum.
  * Replace stale data with UNKNOWN rather than invent a maneuver. */
}
static inline int nav_turn(struct nav_slice input,struct nav_output *out){
 struct nav_slice step={0},maneuver={0},roadinfo={0},instruction={0},road={0};
 unsigned long long type=0,number=0,angle=0;int number_set=0,angle_set=0;
 int have=nav_find(input,1,2,&step,0);if(have<0)return -1;
 if(have){
  int r=nav_find(step,1,2,&maneuver,0);if(r<0)return -1;
  if(r){if(nav_find(maneuver,1,0,0,&type)<0 || nav_find(maneuver,2,0,0,&number)<0)return -1;
   number_set=nav_find(maneuver,2,0,0,&number);angle_set=nav_find(maneuver,3,0,0,&angle);
   if(angle_set<0 || type>0x7fffffff || number>255 || (angle_set && angle>360))return -1;
  }
  r=nav_find(step,4,2,&roadinfo,0);if(r<0)return -1;
  if(r && nav_find(roadinfo,1,2,&road,0)<0)return -1;
  r=nav_find(step,2,2,&instruction,0);if(r<0)return -1;
  struct nav_slice text={0};if(r && nav_find(instruction,1,2,&text,0)<0)return -1;
  if(!road.n)road=text;
 }
 if(road.n>256)return -1;
 for(unsigned i=0;i<road.n;i++)if(!road.p[i])return -1;
 unsigned event,side;nav_maneuver((unsigned)type,&event,&side);
 out->size=0;nav_put(out,10);nav_put(out,road.n);
 for(unsigned i=0;i<road.n;i++)out->wire[out->size++]=road.p[i];
 nav_scalar(out,2,side);nav_scalar(out,3,event);
 if(number_set && event>=11 && event<=13)nav_scalar(out,5,(unsigned)number);
 if(angle_set && event>=11 && event<=13)nav_scalar(out,6,(unsigned)angle);
 return 1;
}
/* Unit3/5 explicitly carry one decimal place; other units are whole-unit
 * labels. Validate grouped thousands instead of treating all punctuation as
 * decimal separators. Unknown formatting falls back to physical metres. */
static inline int nav_display(struct nav_slice text,unsigned unit,unsigned long long *e3){
 if(!text.n || text.n>24)return -1;
 unsigned char normalized[24];unsigned n=0;
 for(unsigned i=0;i<text.n;i++){
  unsigned c=text.p[i];
  if(c==0xc2 && i+1<text.n && text.p[i+1]==0xa0){c=' ';i++;}
  else if(c==0xe2 && i+2<text.n && text.p[i+1]==0x80 && text.p[i+2]==0xaf){c=' ';i+=2;}
  if((c<'0' || c>'9') && c!='.' && c!=',' && c!=' ' && c!='\'')return -1;
  normalized[n++]=(unsigned char)c;
 }
 int decimal=-1;
 if(unit==3 || unit==5){
  for(unsigned i=0;i<n;i++)if(normalized[i]=='.' || normalized[i]==',')decimal=(int)i;
  if(decimal<0 || (unsigned)decimal+2!=n)decimal=-1;
 }
 unsigned end=decimal<0?n:(unsigned)decimal,group=0,separator=0;int grouped=0;
 unsigned long long integer=0;
 for(unsigned i=0;i<end;i++){
  unsigned c=normalized[i];
  if(c>='0' && c<='9'){
   integer=integer*10+c-'0';group++;if(integer>2147483)return -1;
  }else{
   if(!group || (!grouped && group>3) || (grouped && group!=3) ||
      (separator && separator!=c) || (decimal>=0 && c==normalized[decimal]))return -1;
   separator=c;grouped=1;group=0;
  }
 }
 if(!group || (grouped && group!=3))return -1;
 unsigned fraction=0;
 if(decimal>=0){unsigned c=normalized[decimal+1];if(c<'0' || c>'9')return -1;fraction=(c-'0')*100;}
 *e3=integer*1000+fraction;return *e3<=2147483647?0:-1;
}
static inline int nav_distance(struct nav_slice input,struct nav_output *out){
 struct nav_slice step={0},distance={0},text={0};unsigned long long meters=0,time=0,unit=0,display=0;
 int r=nav_find(input,1,2,&step,0);if(r<=0)return r;
 r=nav_find(step,1,2,&distance,0);if(r<=0)return r;
 int meters_set=nav_find(distance,1,0,0,&meters),text_set=nav_find(distance,2,2,&text,0);
 if(meters_set<0 || text_set<0 || nav_find(distance,3,0,0,&unit)<0 || nav_find(step,2,0,0,&time)<0)return -1;
 if(unit<1 || unit>7)return 0;
 int has_display=text_set && !nav_display(text,(unsigned)unit,&display);
 if(!meters_set){
  if(!has_display)return 0;
  if(unit==1)meters=display/1000;
  else if(unit==2 || unit==3)meters=display;
  else if(unit==4 || unit==5)meters=display*1609344/1000000;
  else if(unit==6)meters=display*3048/10000000;
  else meters=display*9144/10000000;
 }
 if(meters>2147483 || time>2147483647)return -1;
 if(!has_display){
  if(unit==1)display=meters*1000;
  else if(unit==2 || unit==3)display=meters;
  else if(unit==4 || unit==5)display=meters*1000000/1609344;
  else if(unit==6)display=meters*10000000/3048;
  else display=meters*10000000/9144;
 }
 if(display>2147483647)return -1;
 out->size=0;nav_scalar(out,1,(unsigned)meters);nav_scalar(out,2,(unsigned)time);
 nav_scalar(out,3,(unsigned)display);nav_scalar(out,4,(unsigned)unit);return 1;
}
#endif
