# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
import struct
S8=lambda v:v-256 if v&128 else v
S12=lambda v:v-4096 if v&2048 else v
A={0x01:'ldrsb d,[s]',0x02:'ldrsb d,[s+r0]',0x03:'ldrsb d,[s]+',0x04:'ldrb d,[s]',0x05:'ldrb d,[s+r0]',0x06:'ldrb d,[s]+',0x07:'ldrh d,[s]',0x08:'ldrh d,[s+r0]',0x09:'ldrh d,[s]+',0x0a:'ldr d,[s]',0x0b:'ldr d,[s+r0]',0x0c:'ldr d,[s]+',0x0d:'strb s,[d]',0x0e:'strb s,[d+r0]',0x0f:'strb s,[d]+',0x10:'strb s,-[d]',0x11:'strh s,[d]',0x12:'strh s,[d+r0]',0x13:'strh s,[d]+',0x14:'strh s,-[d]',0x15:'str s,[d]',0x16:'str s,[d+r0]',0x17:'str s,[d]+',0x18:'str s,-[d]',0x19:'sxtb d,s',0x1a:'sxth d,s',0x1b:'mov d,s',0x1c:'uxtb d,s',0x1d:'uxth d,s',0x1e:'add d,s',0x1f:'adcs d,s',0x20:'sub d,s',0x21:'sbcs d,s',0x22:'mul d,s',0x23:'and d,s',0x24:'orr d,s',0x25:'mvn d,s',0x26:'eor d,s',0x27:'neg d,s',0x28:'ngcs d,s',0x29:'lsl d,s',0x2a:'lsr d,s',0x2b:'asr d,s',0x2e:'cmp.eq d,s',0x2f:'cmp.geu d,s',0x30:'cmp.ges d,s',0x31:'cmp.gtu d,s',0x32:'cmp.gts d,s',0x33:'cmp.nand d,s'}
O12={2:'mov d,fr',3:'mov d,pc',5:'rlxs d',6:'rrxs d',7:'lsls d,1',8:'asrs d,1',9:'cmp.gts d,0',0xa:'b d',0xb:'bl d',0xc:'ldr lr,[d]+',0xd:'str lr,-[d]'}
def one(b,p,base):
    i=struct.unpack_from('<H',b,p)[0];a=p-base;d,s,n=i&15,i>>4&15,i>>8&15;i8=i>>4&255
    f=lambda t:t.replace(' d',' r%d'%d).replace('[d','[r%d'%d).replace('[s','[r%d'%s).replace(',s',',r%d'%s).replace(' s,',' r%d,'%s)
    o=i>>12
    if i in(0,1,2,3,4,9):return{0:'nop',1:'cfr',2:'sfr',3:'ret',4:'wfi',9:'op9'}[i]
    if i>>4 in O12:return f(O12[i>>4])
    if i>>8 in A:return f(A[i>>8])
    if o==4:return'ldrh r%d,=%x'%(d,a+4+i8*2)
    if o==5:
        t=(a&~3)+4+i8*4;q=t+base
        return'ldr r%d,=%s ;@%x'%(d,'%x'%struct.unpack_from('<I',b,q)[0] if 0<=q<len(b)-3 else'?',t)
    if o==6:return'ldr r%d,[r%d+%d]'%(d,s,n*4)
    if o==7:return'str r%d,[r%d+%d]'%(s,d,n*4)
    if o==8:return'cmp.eq r%d,#%d'%(d,S8(i8))
    if o==9:return'mov r%d,#%d'%(d,S8(i8))
    if o==10:return'add r%d,#%d'%(d,S8(i8))
    if o in(11,12,13):return{11:'b',12:'bfs',13:'bfc'}[o]+' %x'%(a+4+2*S12(i&4095))
    h=i>>9
    if h in(0x78,0x79,0x7a):return{0x78:'lsl',0x79:'lsr',0x7a:'asr'}[h]+' r%d,#%d'%(d,i>>4&31)
    return'?%04x'%i
if __name__=='__main__':
    import sys
    b=open(sys.argv[1],'rb').read();s,e,base=[int(x,16) for x in sys.argv[2:5]]
    r=[]
    for p in range(s,e,2):r.append('%4x: %-26s'%(p-base,one(b,p,base)))
    n=(len(r)+2)//3
    for k in range(n):print(' '.join(r[j] for j in(k,k+n,k+2*n) if j<len(r)))
