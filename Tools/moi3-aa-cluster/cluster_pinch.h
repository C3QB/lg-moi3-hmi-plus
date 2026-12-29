/* Opt-in diagnostic only. No application zoom command is assumed. */
#define PINCH_REQUEST_PATH "/tmp/moi3-aa-cluster-pinch.request"
#define PINCH_MAGIC 0x31484350u
struct pinch_state { u32 step,direction;u64 due; };
static u32 pinch_varint(u8 *out,u64 value){
    u32 n=0;do{u8 b=(u8)(value&127);value>>=7;out[n++]=(u8)(b|(value?128:0));}while(value);return n;
}
static u32 pinch_pointer(u8 *out,u32 x,u32 id){
    u8 point[16];u32 n=0;point[n++]=8;n+=pinch_varint(point+n,x);
    point[n++]=16;n+=pinch_varint(point+n,360);point[n++]=24;n+=pinch_varint(point+n,id);
    out[0]=10;out[1]=(u8)n;for(u32 i=0;i<n;i++)out[2+i]=point[i];return n+2;
}
/* DOWN, POINTER_DOWN, eight MOVE samples, POINTER_UP, UP. */
static u32 pinch_packet(u8 *out,u64 timestamp,u32 step,u32 direction){
    u32 half=direction==1?80:160;
    if(step>=2){u32 move=step>9?8:step-1;half=direction==1?80+10*move:160-10*move;}
    u8 touch[64];u32 t=pinch_pointer(touch,640-half,0);
    if(step>0 && step<11)t+=pinch_pointer(touch+t,640+half,1);
    touch[t++]=16;touch[t++]=(step==1 || step==10)?1:0;
    touch[t++]=24;touch[t++]=step==0?0:step==1?5:step==10?6:step==11?1:2;
    u32 n=0;out[n++]=0x80;out[n++]=1;out[n++]=8;n+=pinch_varint(out+n,timestamp);
    out[n++]=26;out[n++]=(u8)t;for(u32 i=0;i<t;i++)out[n++]=touch[i];return n;
}
