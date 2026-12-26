// خادم إشعارات طبق باها: يوصل الطلبات والمكالمات للجوال والشاشة مقفلة (Web Push)
// ما فيه أي سر داخل الكود: مفتاح الإرسال يتولد أول مرة وينحفظ في KV
const DB='https://baha-jaras-default-rtdb.europe-west1.firebasedatabase.app',ORIGIN='https://tabaqbahe-design.github.io';
const enc=new TextEncoder(),b64=a=>btoa(String.fromCharCode(...new Uint8Array(a))).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');
const unb=s=>Uint8Array.from(atob(String(s).replace(/-/g,'+').replace(/_/g,'/')),c=>c.charCodeAt(0));
const cat=(...a)=>{const o=new Uint8Array(a.reduce((n,x)=>n+x.length,0));let i=0;for(const x of a){o.set(x,i);i+=x.length}return o};
const RE=globalThis.__RE||12000;
const ROLE={owner:'المالك',cashier:'الكاشير',control:'الكنترول',waiter:'الكومي'};
const KINDS={gift:'هدية اعتذار',scan:'زبون يطلب خدمة',call:'نداء الموظف',bill:'طلب الحساب',water:'ماء / مناديل',order:'طلب آخر',complaint:'شكوى'};
const okPush=u=>{try{const x=new URL(u);return x.protocol==='https:'&&/(^|\.)(fcm\.googleapis\.com|push\.apple\.com|notify\.windows\.com|push\.services\.mozilla\.com)$/.test(x.hostname)}catch(e){return false}};
class Bad extends Error{constructor(c){super(c);this.c=c}}

async function vapid(env){let v=await env.KV.get('vapid','json');if(v)return v;
  const k=await crypto.subtle.generateKey({name:'ECDSA',namedCurve:'P-256'},true,['sign','verify']);
  v={jwk:await crypto.subtle.exportKey('jwk',k.privateKey),pub:b64(await crypto.subtle.exportKey('raw',k.publicKey))};
  await env.KV.put('vapid',JSON.stringify(v));return v}
async function jwt(v,aud){const key=await crypto.subtle.importKey('jwk',v.jwk,{name:'ECDSA',namedCurve:'P-256'},false,['sign']);
  const t=b64(enc.encode('{"typ":"JWT","alg":"ES256"}'))+'.'+b64(enc.encode(JSON.stringify({aud,exp:Math.floor(Date.now()/1000)+12*3600,sub:ORIGIN})));
  return t+'.'+b64(await crypto.subtle.sign({name:'ECDSA',hash:'SHA-256'},key,enc.encode(t)))}
const hkdf=async(salt,ikm,info,n)=>new Uint8Array(await crypto.subtle.deriveBits({name:'HKDF',hash:'SHA-256',salt,info},await crypto.subtle.importKey('raw',ikm,'HKDF',false,['deriveBits']),n*8));
// تشفير الرسالة حسب RFC 8291 (aes128gcm)
async function seal(sub,text){const ua=unb(sub.keys.p256dh),auth=unb(sub.keys.auth),salt=crypto.getRandomValues(new Uint8Array(16));
  const k=await crypto.subtle.generateKey({name:'ECDH',namedCurve:'P-256'},true,['deriveBits']),as=new Uint8Array(await crypto.subtle.exportKey('raw',k.publicKey));
  const peer=await crypto.subtle.importKey('raw',ua,{name:'ECDH',namedCurve:'P-256'},false,[]),dh=new Uint8Array(await crypto.subtle.deriveBits({name:'ECDH',public:peer},k.privateKey,256));
  const ikm=await hkdf(auth,dh,cat(enc.encode('WebPush: info\0'),ua,as),32),cek=await hkdf(salt,ikm,enc.encode('Content-Encoding: aes128gcm\0'),16),nonce=await hkdf(salt,ikm,enc.encode('Content-Encoding: nonce\0'),12);
  const ct=new Uint8Array(await crypto.subtle.encrypt({name:'AES-GCM',iv:nonce},await crypto.subtle.importKey('raw',cek,'AES-GCM',false,['encrypt']),cat(enc.encode(text),new Uint8Array([2]))));
  return cat(salt,new Uint8Array([0,0,16,0,65]),as,ct)}
async function sendTo(env,pick,msg,ttl){const subs=await env.KV.get('subs','json')||{},v=await vapid(env),L=Object.entries(subs).filter(([,s])=>s.on&&pick(s)).slice(0,20),dead=[],J={};let sent=0;
  await Promise.all(L.map(async([id,s])=>{try{const aud=new URL(s.sub.endpoint).origin;J[aud]=J[aud]||jwt(v,aud);
    const r=await fetch(s.sub.endpoint,{method:'POST',headers:{Authorization:`vapid t=${await J[aud]}, k=${v.pub}`,'Content-Encoding':'aes128gcm','Content-Type':'application/octet-stream',TTL:String(ttl),Urgency:'high'},body:await seal(s.sub,JSON.stringify({...msg,app:s.r}))});
    if(r.status===404||r.status===410)dead.push(id);else if(r.ok)sent++}catch(e){}}));
  if(dead.length){const now=await env.KV.get('subs','json')||{};dead.forEach(d=>delete now[d]);await env.KV.put('subs',JSON.stringify(now))}return{sent}}

const db=async(path,q)=>{const r=await fetch(DB+'/'+path+'.json'+(q?'?'+q:''));if(!r.ok)throw new Bad(r.status===401||r.status===403?401:502);return r.json()};
// قاعدة البيانات نفسها تتأكد من رمز الدخول وتعطينا وظيفة صاحبه
async function who(token){token=String(token||'');let uid;try{uid=JSON.parse(new TextDecoder().decode(unb(token.split('.')[1]))).user_id}catch(e){throw new Bad(401)}
  if(!/^[\w-]{10,64}$/.test(uid||''))throw new Bad(401);const u=await db('users/'+uid,'auth='+encodeURIComponent(token));if(!u||!ROLE[u.r])throw new Bad(403);return{uid,...u}}
const hash=async s=>b64(await crypto.subtle.digest('SHA-256',enc.encode(s))).slice(0,22);
async function cfgOf(topic){try{const o=await db('m/'+topic+'-cfg','orderBy=%22%24key%22&limitToLast=36'),g={};Object.keys(o||{}).sort().forEach(k=>{try{const p=JSON.parse(o[k].m);if(p.type==='cfg')(g[p.v]=g[p.v]||{n:p.n,d:{}}).d[p.i]=p.d}catch(e){}});
  for(const v of Object.keys(g).sort((a,b)=>b-a))if(Object.keys(g[v].d).length===g[v].n)return JSON.parse(Array.from({length:g[v].n},(_,i)=>g[v].d[i]).join(''))}catch(e){}return{}}
function secOf(c,room){const S=c.sections||[],x=(c.roomSec||{})[room];if(x!==undefined&&x!==''&&x!==null)return S[+x]?+x:null;const m=String(room).match(/(\d+)\s*$/),n=m?+m[1]:null;if(n==null)return null;
  const i=S.findIndex(s=>String(s.rooms||'').split(/[,،\s]+/).some(p=>{const q=p.match(/^(\d+)(?:-(\d+))?$/);return q&&n>=+q[1]&&n<=+(q[2]||q[1])}));return i<0?null:i}
const inSec=(s,sec)=>sec==null||s.sec===''||s.sec==null||+s.sec===+sec;

// يعيد الرنين مرتين لين أحد يستلم
async function ringAll(env,ctx,topic,id,pick,msg){const first=await sendTo(env,pick,msg,600);
  if(first.sent&&first.sent<=12&&topic)ctx.waitUntil((async()=>{for(let i=0;i<2;i++){await new Promise(r=>setTimeout(r,RE));
    const h=Object.values(await db('m/'+topic,'orderBy=%22%24key%22&limitToLast=40')||{});if(h.some(r=>{try{const m=JSON.parse(r.m);return(m.type==='ack'||m.type==='cancel')&&m.id===id}catch(e){return false}}))return;await sendTo(env,pick,msg,60)}})().catch(()=>{}));return first}
const API={
  async sub(b,env){const u=await who(b.token),s=b.sub;if(!s||!okPush(s.endpoint)||!s.keys||unb(s.keys.p256dh).length!==65||unb(s.keys.auth).length!==16)throw new Bad(400);
    const id=await hash(s.endpoint+u.r),subs=await env.KV.get('subs','json')||{},sec=u.r==='cashier'?String(u.sec||0):u.r==='waiter'&&['0','1',''].includes(b.sec)?b.sec:'';
    const v={uid:u.uid,r:u.r,sec,on:b.on!==false,sub:{endpoint:s.endpoint,keys:{p256dh:s.keys.p256dh,auth:s.keys.auth}}};
    if(JSON.stringify(subs[id])!==JSON.stringify(v)){subs[id]=v;const k=Object.keys(subs);while(k.length>150)delete subs[k.shift()];await env.KV.put('subs',JSON.stringify(subs))}
    const t=await db('secret/topic','auth='+encodeURIComponent(b.token));if(t&&t!==await env.KV.get('topic'))await env.KV.put('topic',t);return{ok:1}},
  // طلب زبون: نتأكد إنه موجود فعلاً في القاعدة وجديد، وما نرسله مرتين
  async req(b,env,ctx){const topic=await env.KV.get('topic'),key=String(b.key||'');if(!topic||b.topic!==topic||!/^-[\w-]{10,30}$/.test(key))throw new Bad(400);
    const mark=new Request('https://seen.local/'+key);if(await caches.default.match(mark))return{dup:1};
    const x=await db('m/'+topic+'/'+key);if(!x||Date.now()-x.t>120000)throw new Bad(400);let m;try{m=JSON.parse(x.m)}catch(e){throw new Bad(400)}if(m.type!=='req'||!KINDS[m.kind]||+m.due>0)return{skip:1};
    await caches.default.put(mark,new Response('1',{headers:{'Cache-Control':'max-age=300'}}));
    const room=String(m.room||'').slice(0,30),c=await cfgOf(topic);
    if(c.lockOn!==false&&m.kind!=='gift'){const win=Math.min(60,+c.lockMin||60)*60000,h=await db('m/'+topic,'orderBy=%22t%22&startAt='+(Date.now()-3*3600000))||{};
      const L=Object.values(h).map(r=>{try{return{...JSON.parse(r.m),at:r.t}}catch(e){return{}}}),off=new Set(L.filter(r=>r.type==='cancel').map(r=>r.id));
      // مفتوحة: فاتورة ما تسلّمت خلال المدة، أو تسلّمت من أقل من نص ساعة
      const open=o=>{const d=L.filter(r=>r.type==='ack'&&r.id===o.id&&r.status==='done').map(r=>r.at);return d.length?Date.now()<=Math.min(...d)+30*60000:Date.now()-o.at<=win};
      if(!L.some(r=>r.type==='ord'&&r.room===room&&!off.has(r.id)&&open(r)))return{locked:1}}
    const sec=secOf(c,room);return ringAll(env,ctx,topic,m.id,s=>(s.r==='waiter'&&m.kind!=='complaint'||s.r==='cashier')&&inSec(s,sec)||s.r==='owner'&&m.kind==='complaint',{t:'🔔 '+room,b:KINDS[m.kind]+(m.note?' — '+String(m.note).slice(0,120):''),g:'r'+m.id,k:'req'})},
  async evt(b,env,ctx){const u=await who(b.token),sec=b.sec==null||b.sec===''?null:+b.sec,room=String(b.room||'').slice(0,30),inv=String(b.inv||'').slice(0,20),id=String(b.id||'').replace(/[^\w-]/g,'').slice(0,24);
    const name=u.r==='cashier'?'كاشير':u.r==='waiter'?'الكومي '+u.n:ROLE[u.r],boss=u.r==='owner'||u.r==='cashier';
    if(b.k==='test'){ctx.waitUntil(new Promise(r=>setTimeout(r,10000)).then(()=>sendTo(env,s=>s.uid===u.uid,{t:'✅ الإشعارات شغالة',b:'هكذا يوصلك الطلب والاتصال والشاشة مقفلة',g:'test',k:'test'},60)));return{ok:1}}
    if(b.k==='who'&&u.r==='owner'){const S=await env.KV.get('subs','json')||{},on={};for(const s of Object.values(S))on[s.uid]=!!on[s.uid]||s.on;return{on}}
    if(b.k==='drop'&&u.r==='owner'){const S=await env.KV.get('subs','json')||{},n=Object.keys(S).length;for(const i in S)if(S[i].uid===b.uid)delete S[i];if(Object.keys(S).length!==n)await env.KV.put('subs',JSON.stringify(S));return{ok:1}}
    if(b.k==='ready'&&(u.r==='control'||u.r==='owner'))return ringAll(env,ctx,await env.KV.get('topic'),id,s=>s.r==='waiter'&&inSec(s,sec),{t:'🍽️ طلب جاهز — '+room,b:'فاتورة '+inv+'، استلمه من الكنترول',g:'o'+id,k:'req'});
    if(b.k==='ord'&&boss)return sendTo(env,s=>s.r==='control',{t:'🧾 فاتورة جديدة '+inv,b:room,g:'o'+id,k:'req'},600);
    if(b.k==='chg'&&boss)return sendTo(env,s=>s.r==='control',{t:'✏️ تغيير على فاتورة '+inv,b:'افتح التطبيق وشوف التغيير',g:'c'+id,k:'req'},600);
    if(b.k==='call'||b.k==='msg'){const to=String(b.to||'');if(u.r==='waiter')throw new Bad(403);if(to==='waiter'&&u.r!=='owner')throw new Bad(403);
      const pick=s=>s.uid!==u.uid&&(to==='waiter'?s.r==='waiter'&&s.uid===b.uid:to==='all'?s.r!=='waiter':/^cashier[01]$/.test(to)?s.r==='cashier'&&s.sec===to[7]:s.r===to&&s.r!=='waiter');
      return sendTo(env,pick,b.k==='call'?{t:'📞 '+name+' يتصل عليك',b:'اضغط هنا وافتح التطبيق للرد',g:'call',k:'call'}:{t:'💬 رسالة من '+name,b:'افتح التطبيق لقراءتها',g:'msg',k:'msg'},b.k==='call'?30:3600)}
    throw new Bad(400)}
};
export default{async fetch(q,env,ctx){const H={'Access-Control-Allow-Origin':ORIGIN,'Access-Control-Allow-Headers':'content-type','Access-Control-Allow-Methods':'GET,POST','Vary':'Origin'},out=(o,s)=>Response.json(o,{status:s||200,headers:H});
  if(q.method==='OPTIONS')return new Response(null,{headers:H});const p=new URL(q.url).pathname.slice(1);
  try{if(q.method==='GET'&&p==='key')return out({key:(await vapid(env)).pub});if(q.method==='GET')return out({ok:1,name:'baha-push'});
    if(!Object.hasOwn(API,p))return out({e:'not found'},404);const t=await q.text();if(t.length>6000)return out({e:'big'},413);let b;try{b=JSON.parse(t)}catch(e){throw new Bad(400)}return out(await API[p](b||{},env,ctx))}
  catch(e){return out({e:'error'},e.c||500)}}};
