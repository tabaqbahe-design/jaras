// شبكة أولاً عشان التحديثات توصل فوراً، والنسخة المحفوظة احتياط إذا انقطع النت
const C='baha-v2';
self.addEventListener('install',e=>{self.skipWaiting();e.waitUntil(caches.open(C).then(c=>c.addAll(['./','./index.html'])).catch(()=>{}))});
self.addEventListener('activate',e=>e.waitUntil(self.clients.claim()));
self.addEventListener('fetch',e=>{const u=new URL(e.request.url);if(e.request.method!=='GET'||u.origin!==location.origin)return;
  e.respondWith(fetch(e.request).then(r=>{if(r.ok&&e.request.mode==='navigate'){const cp=r.clone();caches.open(C).then(c=>c.put('./index.html',cp))}return r}).catch(()=>caches.match(e.request).then(m=>m||caches.match('./index.html'))))});
// إشعارات الخلفية: توصل والشاشة مقفلة أو التطبيق مغلق
self.addEventListener('push',e=>{let d={};try{d=e.data.json()}catch(x){}const app=/^(owner|cashier|control|waiter)$/.test(d.app)?d.app:'waiter',call=d.k==='call';
  e.waitUntil(self.clients.matchAll({type:'window',includeUncontrolled:true}).then(L=>{
    if(d.k!=='test'&&!/iphone|ipad|ipod|macintosh/i.test(self.navigator.userAgent)&&L.some(c=>c.visibilityState==='visible'&&new URL(c.url).searchParams.get('app')===app))return;
    return self.registration.showNotification(String(d.t||'طبق باها'),{body:String(d.b||''),icon:'icons/'+app+'-192.png',badge:'icons/'+app+'-192.png',dir:'rtl',lang:'ar',tag:String(d.g||'baha'),renotify:true,requireInteraction:call||d.k==='req',silent:false,vibrate:call?[900,400,900,400,900,400,900,400,900]:[400,150,400,150,400],data:{app}})}))});
self.addEventListener('notificationclick',e=>{e.notification.close();const app=(e.notification.data||{}).app||'waiter';
  e.waitUntil(self.clients.matchAll({type:'window',includeUncontrolled:true}).then(L=>{const c=L.find(c=>new URL(c.url).searchParams.get('app')===app);return c?c.focus():self.clients.openWindow('./?app='+app)}))});
