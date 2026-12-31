// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
/* node rawcheck.js [--original PHOTO.ARW] files or folders
   Checks the RAW files of the camera app (ARW and DNG) without any other program: the structure, all sizes, that everything lies inside the
   file, that the pictures inside decode, and every block of the sensor's data. Only reads. With an ARW that the camera made itself, the
   structure is compared with that one. ERROR means damaged, LOOK means open the photo and look at that place. Ends with 1 after an error. */
'use strict';
const fs=require('fs'),path=require('path');
const W=6048,H=4024,A7=W*H,DNG=W*11/8,SIZE=[0,1,1,2,4,8,1,1,2,4,8,4,8,4],CFA='0,1,1,2';

/** One tag list. Every value must lie inside the file. */
function tags(b,at){
 if(at<8||at+2>b.length)throw Error('tag list at '+at+' lies outside the file');
 const n=b.readUInt16LE(at),r={next:0};if(n<1||n>300||at+6+12*n>b.length)throw Error('tag list at '+at+' has '+n+' tags');
 for(let i=0;i<n;i++){
  const p=at+2+12*i,k=b.readUInt16LE(p),type=b.readUInt16LE(p+2),count=b.readUInt32LE(p+4);if(!SIZE[type])throw Error('tag 0x'+k.toString(16)+' has type '+type);
  const size=SIZE[type]*count,from=size<=4?p+8:b.readUInt32LE(p+8);if(from+size>b.length)throw Error('tag 0x'+k.toString(16)+' lies outside the file');
  r[k]={type,count,size,at:from};
 }
 r.next=b.readUInt32LE(at+2+12*n);return r;
}
function values(b,t){
 const r=[];if(!t)return r;
 for(let i=0;i<t.count;i++){const p=t.at+i*SIZE[t.type];r.push(t.type===3?b.readUInt16LE(p):t.type===8?b.readInt16LE(p):t.type===4||t.type===13?b.readUInt32LE(p):t.type===9?b.readInt32LE(p):t.type===5?b.readUInt32LE(p)/b.readUInt32LE(p+4):t.type===10?b.readInt32LE(p)/b.readInt32LE(p+4):b[p]);}
 return r;
}
const text=(b,t)=>t?b.toString('latin1',t.at,t.at+t.size).replace(/\0[^]*$/,'').trim():'';
/** Sony's cipher around the hidden list. Both directions are the same. */
function unmask(b,at,n,key){
 const p=new Uint32Array(128),o=Buffer.from(b.subarray(at,at+n));
 for(let i=0;i<4;i++)p[i]=key=Math.imul(key,48828125)+1>>>0;
 p[3]=p[3]<<1|(p[0]^p[2])>>>31;for(let i=4;i<127;i++)p[i]=(p[i-4]^p[i-2])<<1|(p[i-3]^p[i-1])>>>31;
 for(let i=0;i<127;i++)p[i]=p[i]<<24|(p[i]&0xff00)<<8|p[i]>>>8&0xff00|p[i]>>>24;
 for(let i=0,q=127;i<n>>2;i++,q++){p[q&127]=p[q+1&127]^p[q+65&127];o.writeUInt32LE((o.readUInt32LE(4*i)^p[q&127])>>>0,4*i);}
 return o;
}
/** Goes through a whole baseline JPEG, every coefficient of it. Returns width and height, or throws. */
function jpeg(b){
 if(b[0]!==0xff||b[1]!==0xd8)throw Error('no JPEG begins there');
 const tables={};let p=2,w=0,h=0,comps=[],every=0;
 for(;;){
  if(b[p]!==0xff)throw Error('no marker at '+p);while(b[p+1]===0xff)p++;
  const m=b[p+1],len=b.readUInt16BE(p+2),q=p+4,end=p+2+len;if(end>b.length)throw Error('part at '+p+' is cut off');
  if(m===0xc0||m===0xc1){h=b.readUInt16BE(q+1);w=b.readUInt16BE(q+3);comps=[];for(let i=0;i<b[q+5];i++)comps.push({id:b[q+6+3*i],h:b[q+7+3*i]>>4,v:b[q+7+3*i]&15});}
  else if(m===0xc2||m===0xd9)throw Error('unexpected marker '+m.toString(16));
  else if(m===0xdd)every=b.readUInt16BE(q);
  else if(m===0xc4)for(let i=q;i<end;){
   const id=b[i++],n=b.subarray(i,i+16);i+=16;const look=new Uint16Array(65536);let code=0;
   for(let l=1;l<=16;l++){for(let k=0;k<n[l-1];k++,code++){if(i>=end||code>=1<<l)throw Error('bad code table');look.fill(l<<8|b[i++],code<<16-l,code+1<<16-l);}code<<=1;}
   tables[id]=look;
  }
  else if(m===0xda){
   for(let i=0;i<b[q];i++){const c=comps.find(c=>c.id===b[q+1+2*i]);if(!c)throw Error('unknown part of the picture');c.dc=tables[b[q+2+2*i]>>4];c.ac=tables[16|b[q+2+2*i]&15];}
   if(!w||!h||b[q]!==comps.length||comps.some(c=>!c.dc||!c.ac))throw Error('unexpected scan');p=end;break;
  }
  p=end;
 }
 let acc=0,have=0;
 const fill=()=>{while(have<=16){let v=0;if(p<b.length){if(b[p]!==0xff)v=b[p++];else if(b[p+1]===0){v=0xff;p+=2;}else over++;}else over++;acc=(acc<<8|v)&0xffffff;have+=8;}};let over=0;
 const sym=t=>{fill();const x=t[acc>>have-16&0xffff];if(!x)throw Error('damaged at byte '+p);have-=x>>8;if(over*8>have)throw Error('cut off at byte '+p);return x&255;};
 const skip=n=>{fill();have-=n;if(over*8>have)throw Error('cut off at byte '+p);};
 const H1=Math.max(...comps.map(c=>c.h)),V1=Math.max(...comps.map(c=>c.v)),count=Math.ceil(w/8/H1)*Math.ceil(h/8/V1);
 for(let u=0;u<count;u++){
  if(every&&u&&u%every===0){if(b[p]!==0xff||(b[p+1]&0xf8)!==0xd0)throw Error('restart marker missing');p+=2;acc=have=over=0;}
  for(const c of comps)for(let i=c.h*c.v;i>0;i--){
   const d=sym(c.dc);if(d>11)throw Error('damaged at byte '+p);skip(d);
   for(let k=1;k<64;k++){const s=sym(c.ac);if(s===0)break;if(s===0xf0){k+=15;continue;}k+=s>>4;if(k>63||(s&15)===0)throw Error('damaged at byte '+p);skip(s&15);}
  }
 }
 // Codes find their way again after damage, but then the number of blocks is wrong.
 const rest=p;for(;p+1<b.length&&!(b[p]===0xff&&b[p+1]===0xd9);p++)if(p-rest>16||b[p]===0xff&&b[p+1]!==0&&b[p+1]!==0xff)throw Error('more data than picture');
 if(p+1>=b.length)throw Error('has no end');
 return w+'x'+h;
}
/** Row numbers as ranges, the first few. */
function rows(l){const r=[];for(const y of l){const z=r[r.length-1];if(z&&z[1]===y-1)z[1]=y;else r.push([y,y]);}return r.slice(0,8).map(z=>z[0]===z[1]?''+z[0]:z[0]+' to '+z[1]).join(', ')+(r.length>8?' and '+(r.length-8)+' more places':'');}
/** Every block of Sony's compressed rows. line gets the 11 bit values of each row. */
function arwRows(b,at,line,say){
 const bad=[],empty=[];let blocks=0,equal=0;
 for(let y=0;y<H;y++){
  let wrong=0,zero=true;const v=line(y);
  for(let x=0;x<W;x+=16){
   const p=at+y*W+x,a=b.readUInt32LE(p),mx=a&2047,mn=a>>>11&2047,im=a>>>22&15,ii=a>>>26&15,d=mx-mn,s=(d>=128)+(d>=256)+(d>=512)+(d>=1024);
   if(a!==0)zero=false;
   // The largest and the smallest value of a block. Foreign bytes break this in about half of all blocks.
   if(d<0||im===ii&&d!==0){wrong++;continue;}
   if(im===ii)equal++;
   // A block holds every second value of 32, the next block those between.
   let k=30;for(let i=0;i<16;i++){let z;if(i===im)z=mx;else if(i===ii)z=mn;else{if(k+7>128)break;const c=p+(k>>3);z=Math.min(2047,((b[c]|(k+7>>3<16?b[c+1]:0)<<8)>>(k&7)&127)*(1<<s)+mn);k+=7;}v[(x>>5<<5)+(x>>4&1)+2*i]=z;}
  }
  blocks+=W/16;if(wrong)bad.push(y);if(zero)empty.push(y);
 }
 if(bad.length)say('ERROR','damaged blocks in '+bad.length+' rows: '+rows(bad));
 if(empty.length)say('ERROR','empty rows: '+rows(empty));
 return blocks+' blocks'+(equal?', '+equal+' of one value':'');
}
function dngRows(b,at,line,say){
 const empty=[];
 for(let y=0;y<H;y++){
  const v=line(y);let p=at+y*DNG,z=0,n=0,any=0;for(let x=0;x<W;x++){while(n<11){any|=b[p];z=(z<<8|b[p++])&0x3ffff;n+=8;}n-=11;v[x]=z>>n&2047;}
  if(!any)empty.push(y);
 }
 if(empty.length)say('ERROR','empty rows: '+rows(empty));
 return H+' rows';
}
/** Compares every row with the last one of the same colours, and marks those that differ much more than the rows around them. A damaged
    stripe does that, and so does a straight edge in the photo. */
function stripes(){
 const last=[new Uint16Array(W),new Uint16Array(W)],diff=new Float64Array(H);let now=null,y0=-1;
 const end=()=>{if(y0<0)return;const o=last[y0&1];let d=0;for(let x=0;x<W;x+=3)d+=Math.abs(now[x]-o[x]);diff[y0]=y0<2?-1:d*3/W;last[y0&1]=now;now=o;};
 return {line(y){end();if(!now)now=new Uint16Array(W);y0=y;return now;},found(){
  end();const r=[];for(let y=2;y<H;y++){const a=[];for(let i=Math.max(2,y-24);i<=Math.min(H-1,y+24);i++)if(Math.abs(i-y)>2)a.push(diff[i]);a.sort((p,q)=>p-q);if(diff[y]>6*a[a.length>>1]+24)r.push(y);}return r;}};
}
function check(file,original){
 const b=fs.readFileSync(file),out=[],say=(kind,s)=>out.push([kind,s]),info={},dng=/\.dng$/i.test(file);
 const need=(ok,s)=>{if(!ok)say('ERROR',s);return ok;};
 try{
  if(!need(b.length>1000&&b.toString('latin1',0,4)==='II*\0',b.length<1000?'only '+b.length+' bytes':'the front is empty or no RAW'))return out;
  const a0=tags(b,b.readUInt32LE(4)),ex=a0[0x8769]?tags(b,values(b,a0[0x8769])[0]):{};
  const one=(d,k)=>values(b,d[k])[0],eq=(d,k,v,s)=>need(values(b,d[k]).join()===String(v),s+' is '+values(b,d[k]).slice(0,8).join()+', not '+v);
  const raw=dng?a0:tags(b,need(a0[0x14a],'no tag list for the sensor data')?one(a0,0x14a):0);
  need(text(b,a0[0x110])==='ILCE-7','camera is "'+text(b,a0[0x110])+'"');
  eq(raw,256,W,'width');eq(raw,257,H,'height');eq(raw,259,dng?1:32767,'compression');eq(raw,262,32803,'kind of picture');eq(raw,33422,CFA,'order of the colours');
  const at=values(b,raw[273]),n=values(b,raw[279]),size=dng?DNG*H:A7;need(at.length===1&&n.length===1&&n[0]===size,'sensor data of '+n+' bytes, not '+size);
  let end=0,there=true;at.forEach((p,i)=>{there=need(p>0&&p+n[i]<=b.length,'sensor data from '+p+' to '+(p+n[i])+', the file has '+b.length)&&there;end=Math.max(end,p+n[i]);});
  // The pictures inside.
  const small=(d,what)=>{
   const p=one(d,0x201),s=one(d,0x202);if(p===undefined||s===undefined)return say('LOOK',what+': there is none');if(!s)return say('INFO',what+': left empty');
   if(!need(p+s<=b.length,what+' from '+p+' to '+(p+s)+' lies outside the file'))return;need(p>=end||p+s<=at[0],what+' lies in the sensor data');
   end=Math.max(end,p+s);try{say('INFO',what+' '+jpeg(b.subarray(p,p+s))+' '+s+' bytes'+(p>at[0]?' behind the data':''));}catch(e){say('ERROR',what+' does not decode: '+e.message);}
  };
  if(!dng){small(a0,'preview');if(a0.next)small(tags(b,a0.next),'thumbnail');}
  // The photo's own notes. Without them the app used the pattern's front.
  const date=text(b,ex[0x9003]);need(/^2\d{3}:(0[1-9]|1[0-2]):/.test(date),'no date, so the notes of the photo are missing and the white balance is wrong');
  const s=one(ex,0x829a);need(s>0,'no exposure time');
  if(dng){
   eq(raw,258,11,'bits');need(b.length===end,'file has '+b.length+' bytes, not '+end);
   const wb=values(b,raw[50728]);need(wb.length===3&&wb.every(v=>v>0&&v<8),'white balance '+wb);info.balance=wb.map(v=>Math.round(1024/v)).join(' ');
   const c=values(b,raw[50712]);need(c.length===2048&&c.every((v,i)=>!i||v>=c[i-1]),'steps of the brightness');
   need(raw[50721]&&raw[50706]&&raw[50708],'colour matrix, version or camera name missing');
  }else{
   need(one(ex,0xa002)===6000&&one(ex,0xa003)===4000,'says it has '+one(ex,0xa002)+'x'+one(ex,0xa003)+' pixels, not 6000x4000');
   const m=ex[0x927c].at,notes=tags(b,b.toString('latin1',m,m+3)==='SON'?m+12:m),t=notes[0x9408],plain=[];for(let i=0;i<256;i++)plain[i]=i;for(let i=0;i<249;i++)plain[i*i*i%249]=i;
   const long=t=>b.readUInt32LE(t.at),pr=tags(b,long(a0[0xc634])),from=long(pr[0x7200]),len=long(pr[0x7201]);need(from+len<=b.length,'hidden list outside the file');
   const hid=Buffer.from(b);unmask(b,from,len,long(pr[0x7221])).copy(hid,from);const w=values(hid,tags(hid,from)[0x7313]);info.balance=[w[0],w[1],w[3]].join(' ');
   if(need(t&&t.size>0x2bc,'Sony\'s note about the white balance is missing')){
    const g=i=>plain[b[t.at+i]]|plain[b[t.at+i+1]]<<8;
    if(need(g(0x2b8)===1024,'Sony\'s notes are not enciphered once'))need(w.length===4&&w[0]===g(0x2b6)&&w[3]===g(0x2ba),'white balance '+w+', but the notes say '+g(0x2b6)+' 1024 '+g(0x2ba));
   }
   if(b.length!==end)say(original?'INFO':'LOOK','file goes on for '+(b.length-end)+' bytes behind its last part');
  }
  say('INFO',date+', '+(s<1?'1/'+Math.round(1/s):s)+' s, white balance '+info.balance+', '+b.length+' bytes');
  if(there&&n[0]===size){const z=stripes();say('INFO','all '+(dng?dngRows:arwRows)(b,at[0],z.line,say)+' decoded');const f=z.found();if(f.length)say('LOOK','rows that differ from those around them, damaged or a straight edge in the photo: '+rows(f));}
  info.kinds=[['IFD0',a0],['Exif',ex],['RAW',raw]];info.b=b;
  if(original&&original!==true&&!dng)compare(original,info,say);
 }catch(e){say('ERROR',e.message);}
 out.info=info;return out;
}
/** Tags that the camera's own file has and this one has not, or in another form. */
function compare(o,x,say){
 o.kinds.forEach(([name,a],i)=>{
  const c=x.kinds[i][1];for(const k in a){if(k==='next')continue;const s=name+' tag 0x'+(+k).toString(16);if(!c[k])say('LOOK',s+' is missing');else if(c[k].type!==a[k].type)say('ERROR',s+' has another type');
   else if(name==='RAW'&&k!=='273'&&values(o.b,a[k]).join()!==values(x.b,c[k]).join())say(+k<0x7000||+k===0x7010?'ERROR':'LOOK',s+' differs from the original');}});
}
function main(args){
 let original=null;const files=[];
 const add=(f,named)=>{if(fs.statSync(f).isDirectory())for(const n of fs.readdirSync(f).sort())add(path.join(f,n));else if(named||/\.(arw|dng)$/i.test(f)||/^R\d{7}\.TMP$/i.test(path.basename(f)))files.push(f);};
 let failed=0;const show=(f,r)=>{const bad=r.some(l=>l[0]==='ERROR');console.log((bad?'DAMAGED ':'OK      ')+f);for(const l of r)console.log('   '+l[0].padEnd(6)+l[1]);return bad;};
 for(let i=0;i<args.length;i++)if(args[i]==='--original'){const f=args[++i];if(!f)break;const r=check(f,true);if(show(f+' (the original)',r))console.log('   Errors in a file of the camera itself: then this tool is wrong about them, or it is no a7 file.');if(r.info&&r.info.kinds)original=r.info;}else add(args[i],true);
 if(!files.length&&!original){console.log('node rawcheck.js [--original PHOTO.ARW] files or folders');return 2;}
 for(const f of files){
  if(/\.tmp$/i.test(f)){failed++;console.log('LEFT    '+f+'\n   a RAW that never got its name, '+fs.statSync(f).size+' bytes');continue;}
  if(show(f,check(f,original)))failed++;
 }
 console.log(files.length+' files, '+failed+' with errors');return failed?1:0;
}
if(require.main===module)process.exitCode=main(process.argv.slice(2));else module.exports={check,jpeg,main};
