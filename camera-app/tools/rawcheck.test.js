// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// node --test camera-app/tools/rawcheck.test.js   rawcheck.js on made-up files: whole ones, and ones with every kind of damage.
'use strict';
const test=require('node:test'),assert=require('node:assert'),fs=require('fs'),os=require('os'),path=require('path');
const {check}=require('./rawcheck.js');
const W=6048,H=4024,FRONT=fs.readFileSync(path.join(__dirname,'../UmbraApp/raw/FRONT.BIN')),dir=fs.mkdtempSync(path.join(os.tmpdir(),'rawcheck'));
test.after(()=>fs.rmSync(dir,{recursive:true}));
const tag=(b,d,k)=>{for(let i=0;i<b.readUInt16LE(d);i++)if(b.readUInt16LE(d+2+12*i)===k)return d+10+12*i;throw Error('no tag '+k);};
const notes=(b,e)=>{const m=b.readUInt32LE(tag(b,e,0x927c));return b[m]===83?m+12:m;};
const pixel=(x,y)=>300+(x>>4)+(y>>3)+((x*7+y*13)%23)*(x>3000?9:1);
/** Four rows of made-up sensor data, as Sony packs them, over and over with a slow change. */
function sensor(){
 const o=Buffer.alloc(W*H);
 for(let y=0;y<H;y++)for(let x=0;x<W;x+=16){
  const v=[];for(let i=0;i<16;i++)v.push(Math.min(2047,pixel((x>>5<<5)+(x>>4&1)+2*i,y)));
  const mx=Math.max(...v),mn=Math.min(...v),im=v.indexOf(mx);let ii=v.indexOf(mn);if(im===ii)ii=im+1&15;const d=mx-mn,s=(d>=128)+(d>=256)+(d>=512)+(d>=1024);
  const p=y*W+x;o.writeUInt32LE((mx|mn<<11|im<<22|ii<<26)>>>0,p);let k=30;
  for(let i=0;i<16;i++)if(i!==im&&i!==ii){const q=Math.min(127,v[i]-mn+(1<<s>>1)>>s)<<(k&7),c=p+(k>>3);o[c]|=q&255;if(q>255)o[c+1]|=q>>8;k+=7;}
 }
 return o;
}
const DATA=sensor();
/** The pattern's front with the notes of a photo, as Header.java fills it. */
function front(){
 const f=Buffer.from(FRONT),e=f.readUInt32LE(tag(f,f.readUInt32LE(4),0x8769)),m=notes(f,e);
 f.write('2026:12:31 12:00:00',f.readUInt32LE(tag(f,e,0x9003)),'latin1');const t=f.readUInt32LE(tag(f,e,0x829a));f.writeUInt32LE(1,t);f.writeUInt32LE(125,t+4);
 // The white balance that stands in the pattern's hidden list, enciphered once.
 const w=f.readUInt32LE(tag(f,m,0x9408)),put=(i,v)=>{for(const c of [v&255,v>>8]){f[w+i++]=c<249?c*c*c%249:c;}};put(0x2b6,WHITE[0]);put(0x2b8,1024);put(0x2ba,WHITE[1]);return f;
}
let WHITE=[1,1];
function run(name,b){const f=path.join(dir,name);fs.writeFileSync(f,b);const r=check(f,null);fs.unlinkSync(f);return r.filter(l=>l[0]!=='INFO').map(l=>l.join(' '));}
function arw(change){const b=Buffer.concat([front(),DATA]);if(change)change(b);return run('_DSC0001.ARW',b);}
test('the pattern\'s own white balance is found',()=>{
 const l=arw();assert.equal(l.length,1);const m=/white balance (\d+),\d+,\d+,(\d+)/.exec(l[0]);WHITE=[+m[1],+m[2]];
});
test('a whole ARW',()=>assert.deepEqual(arw(),[]));
test('a whole ARW with the preview behind the data',()=>{
 const f=front(),d=f.readUInt32LE(4),p=f.readUInt32LE(tag(f,d,0x201)),n=f.readUInt32LE(tag(f,d,0x202)),v=Buffer.from(f.subarray(p,p+n));
 f.fill(0,p);f.writeUInt32LE(f.length+DATA.length,tag(f,d,0x201));assert.deepEqual(run('_DSC0002.ARW',Buffer.concat([f,DATA,v])),[]);
 assert.match(run('_DSC0002.ARW',Buffer.concat([f,DATA,v.subarray(0,n-9)])).join(),/preview .* lies outside the file/);
});
test('the pattern\'s front without the notes of the photo',()=>assert.match(run('_DSC0003.ARW',Buffer.concat([FRONT,DATA])).join(),/no date.*not enciphered once/));
test('an empty front',()=>assert.match(arw(b=>b.fill(0,0,FRONT.length)).join(),/front is empty/));
test('a stripe of other bytes',()=>{
 const l=arw(b=>{let r=1;for(let i=0;i<30*W;i++){r=Math.imul(r,1103515245)+12345>>>0;b[FRONT.length+1000*W+i]=r>>>16;}}).join();assert.match(l,/damaged blocks in 30 rows: 1000 to 1029/);
});
test('a stripe of another photo is worth a look',()=>assert.match(arw(b=>DATA.copy(b,FRONT.length+500*W,3000*W,3024*W)).join(),/^LOOK rows that differ.*500/));
test('rows that were never written',()=>assert.match(arw(b=>b.fill(0,FRONT.length+4000*W)).join(),/empty rows: 4000 to 4023/));
test('a file that ends too soon',()=>assert.match(run('_DSC0004.ARW',Buffer.concat([front(),DATA.subarray(0,20000000)])).join(),/ERROR sensor data from/));
test('the size of the small JPEG',()=>assert.match(arw(b=>{const e=b.readUInt32LE(tag(b,b.readUInt32LE(4),0x8769));b.writeUInt32LE(624,tag(b,e,0xa002));}).join(),/says it has 624x4000/));
test('compared with an original',()=>{
 const o=path.join(dir,'_DSC0009.ARW'),b=Buffer.concat([front(),DATA]);fs.writeFileSync(o,b);const first=check(o,true);assert.ok(!first.some(l=>l[0]!=='INFO'));
 assert.ok(!check(o,first.info).some(l=>l[0]!=='INFO'));const raw=b.readUInt32LE(tag(b,b.readUInt32LE(4),0x14a));b.writeUInt16LE(12,tag(b,raw,258));fs.writeFileSync(o,b);
 assert.match(check(o,first.info).join(';'),/ERROR,RAW tag 0x102 differs/);
});
test('a damaged preview',()=>assert.match(arw(b=>{const d=b.readUInt32LE(4),p=b.readUInt32LE(tag(b,d,0x201)),n=b.readUInt32LE(tag(b,d,0x202)),end=b.indexOf(Buffer.from([255,0xd9]),p);b.fill(0,p+end>>1,p+n);}).join(),/preview does not decode/));
test('notes that are enciphered twice',()=>assert.match(arw(b=>{const e=b.readUInt32LE(tag(b,b.readUInt32LE(4),0x8769)),m=notes(b,e),p=b.readUInt32LE(tag(b,m,0x9408))+0x2b8;for(let i=p;i<p+2;i++)b[i]=b[i]*b[i]*b[i]%249;}).join(),/not enciphered once/));
/** A DNG with the tags that Dng.java writes. */
function dng(change){
 const le=(n,v)=>{const b=Buffer.alloc(n*v.length);v.forEach((x,i)=>b.writeUIntLE(x,n*i,n));return b;},s=v=>[3,v.length,le(2,v)],l=(...v)=>[4,v.length,le(4,v)],r=(...v)=>[5,v.length/2,le(4,v)],t=x=>[2,x.length+1,Buffer.from(x+'\0')];
 const f=Buffer.alloc(8192),DATE='2026:12:31 12:00:00',at=8000;f.write('II*\0\x08\0\0\0','latin1');
 const write=(d,p)=>{const k=Object.keys(d);let more=p+6+12*k.length;f.writeUInt16LE(k.length,p);k.forEach((x,i)=>{const q=p+2+12*i,[y,n,b]=d[x];f.writeUInt16LE(+x,q);f.writeUInt16LE(y,q+2);f.writeUInt32LE(n,q+4);if(b.length<=4)b.copy(f,q+8);else{f.writeUInt32LE(more,q+8);b.copy(f,more);more+=b.length+1&~1;}});};
 write({256:l(W),257:l(H),258:s([11]),259:s([1]),262:s([32803]),272:t('ILCE-7'),273:l(8192),279:l(8316*H),33422:[1,4,Buffer.from([0,1,1,2])],34665:l(at),50706:[1,4,Buffer.from([1,4,0,0])],50708:t('Sony ILCE-7'),50712:s([...Array(2048).keys()]),50721:r(...Array(18).fill(1)),50728:r(1024,2412,1,1,1024,1688)},8);
 write({0x829a:r(1,125),0x9003:t(DATE)},at);
 const o=Buffer.alloc(8316*H);for(let y=0,p=0;y<H;y++)for(let x=0,z=0,n=0;x<W;x++){z=(z&0x3ff)<<11|Math.min(2047,pixel(x,y));n+=11;while(n>=8){n-=8;o[p++]=z>>n;}}
 const b=Buffer.concat([f,o]);if(change)change(b);return run('_DSC0005.DNG',b);
}
test('a whole DNG',()=>assert.deepEqual(dng(),[]));
test('a DNG with a stripe of something else',()=>assert.match(dng(b=>b.fill(0x5a,8192+8316*2000,8192+8316*2020)).join(),/rows that differ.*2000/));
test('a DNG with bytes too many',()=>{const l=[];dng(b=>{l.push(...run('_DSC0006.DNG',Buffer.concat([b,Buffer.alloc(9)])));});assert.match(l.join(),/file has .* bytes, not/);});
