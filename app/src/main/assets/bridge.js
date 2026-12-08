(() => {
 const pending=new Map();let seq=0;const listeners=new Set();
 const native=window.TheodorNative;
 window.TH={available:!!native, on(fn){listeners.add(fn);return()=>listeners.delete(fn)},call(op,fields={}){return new Promise((resolve,reject)=>{if(!native)return reject(Error('Android bridge unavailable'));const id=++seq;const timeout=setTimeout(()=>{pending.delete(id);reject(Error('Android operation timed out'));},op==='connect'?90000:op==='export'?300000:20000);pending.set(id,{resolve,reject,timeout});native.postMessage(JSON.stringify({op,id,...fields}));})}};
 if(native)native.onmessage=e=>{try{const m=JSON.parse(e.data);if(m.event){for(const fn of listeners)fn(m.event,m.value);return;}const p=pending.get(m.id);if(!p)return;pending.delete(m.id);clearTimeout(p.timeout);m.ok?p.resolve(m.value):p.reject(Error(m.value||'Operation failed'));}catch(e){console.error(e)}};
})();