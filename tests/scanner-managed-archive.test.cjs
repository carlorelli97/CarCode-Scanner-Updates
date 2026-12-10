const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
const source=fs.readFileSync('app/src/main/assets/sync.js','utf8');
const read=f=>fs.readFileSync('app/src/main/java/it/carcode/scanner/'+f+'.java','utf8');
const publicDevice='F'.repeat(32), classic='legacy-device-id-inside-handheld';
const manual={url:'https://script.google.com/macros/s/FAKE/exec',token:'manual secret stays on its old route'};
function make({mode='automatic',savedManual=null,cache=null}={}){
 const nodes=new Map(),storage=new Map([['carcode-device',classic],['carcode-v1','legacy data not re-written']]);
 if(savedManual)storage.set('carcode-sync',JSON.stringify(savedManual));
 const calls=[],writes=[];let loads=0,reloads=0,modeNow=mode;
 const el=id=>{if(!nodes.has(id))nodes.set(id,{textContent:'',value:'',prepend(){},disabled:false});return nodes.get(id)};
 const native={archiveMode:()=>modeNow,archiveDevice:()=>publicDevice,readArchiveCache:()=>{loads++;return cache?JSON.stringify(cache):'';},
  writeArchiveCache:raw=>writes.push(['archive',JSON.parse(raw)]),syncArchive:raw=>calls.push({kind:'managed',body:JSON.parse(raw)}),
  sync:(url,raw)=>calls.push({kind:'manual',url,body:JSON.parse(raw)})};
 const document={createElement:()=>el('panel'),addEventListener(){},querySelectorAll:()=>[],hidden:false};
 const timers=[],ctx=vm.createContext({document,CarCodeNative:native,$:el,
  localStorage:{getItem:k=>storage.get(k)??null,setItem:(k,v)=>{writes.push(['local',k,v]);storage.set(k,v)}},
  save(){},render(){},selectOrder(){},receiveScan(){},notify(){},visibleTab:()=>false,location:{reload(){reloads++}},
  setTimeout:(f,n)=>{if(!n)timers.push(f);return 1},clearTimeout(){},setInterval(){},
  state:{catalog:{},orders:{OLD:{lines:[],owner:classic}},history:[],current:'OLD',operator:'test'}});
 ctx.window=ctx;
 vm.runInContext(source,ctx);
 const evalJs=expr=>vm.runInContext(expr,ctx);
 const answer=(o)=>{ctx.window.syncResult(JSON.stringify(o));while(timers.length)timers.shift()();};
 return {ctx,calls,writes,el,evalJs,answer,get loads(){return loads},get reloads(){return reloads},mode(v){modeNow=v}};
}
const full={ok:true,serverTime:new Date().toISOString(),orders:{},catalog:{}};
test('authoritative device and managed native transport; no secrets or imports',async()=>{
 const x=make();
 assert.equal(x.evalJs('device'),publicDevice);
 assert.equal(x.el('manualSync').hidden,true);
 assert.equal(x.el('sharedCsv').disabled,true);
 assert.equal(x.el('orderFile').disabled,true);
 assert.deepEqual(x.calls,[{kind:'managed',body:{action:'pull',compact:true}}]);
 await assert.rejects(x.ctx.requestSync('import',{}),/non consentita/);
 await assert.rejects(x.ctx.requestSync('alias',{}),/non consentita/);
 await x.el('sharedCsv').onchange();
 assert.equal(x.calls.length,1);
 x.answer(full);
 await Promise.resolve();
 assert.match(x.el('syncStatus').textContent,/collegato automaticamente/);
 const scan=x.ctx.requestSync('scan',{id:'ID1',code:'SKU1'});
 assert.deepEqual(x.calls.at(-1),{kind:'managed',body:{id:'ID1',code:'SKU1',action:'scan',compact:true}});
 x.answer(full);await scan;
 assert.equal(x.writes.some(row=>row[0]==='local'),false);
});
test('prior manual configuration wins; legacy device and local order untouched',()=>{
 const x=make({savedManual:manual});
 assert.equal(x.evalJs('device'),classic);
 assert.equal(x.evalJs('managed'),null);
 assert.equal(x.loads,0);
 assert.equal(x.el('sharedCsv').disabled,false);
 assert.equal(x.ctx.state.orders.OLD.owner,classic);
 assert.deepEqual(x.calls[0],{kind:'manual',url:manual.url,body:{token:manual.token,device:classic,action:'pull',compact:true}});
 x.mode('pending');x.ctx.carcodeArchiveChanged();
 assert.equal(x.reloads,0);
});
test('not approved: do not touch either cache or request first-time auth reset',async()=>{
 const x=make({mode:'pending'});
 assert.equal(x.loads,0);
 assert.equal(x.calls.length,0);
 assert.equal(x.el('refreshSync').disabled,true);
 assert.equal(x.el('sharedCsv').disabled,true);
 assert.match(x.el('syncStatus').textContent,/in attesa/);
 await assert.rejects(x.ctx.requestSync('pull'),/in attesa/);
 x.ctx.save();
 assert.deepEqual(x.writes,[]);
 x.mode('automatic');x.ctx.carcodeArchiveChanged();
 assert.equal(x.reloads,1);
});
test('managed cache is separate and owner comparison keeps current if caller owns it',()=>{
 const order={owner:publicDevice,lines:[],receivedAt:new Date().toISOString()};
 const x=make({cache:{state:{orders:{A:order},catalog:{},history:[],operator:'Operatore',current:'A'},serverOffset:12}});
 assert.equal(x.loads,1);
 assert.equal(x.ctx.state.current,'A');
 x.ctx.applyRemote({...full,orders:{A:order}});
 assert.equal(x.ctx.state.current,'A');
 x.evalJs('flushCache()');
 assert.equal(x.writes.at(-1)[0],'archive');
 assert.equal(x.writes.some(row=>row[0]==='local'),false);
});
test('legacy binding makes no scoped archive call and keeps old local cache',()=>{
 const x=make({mode:''});
 assert.equal(x.evalJs('device'),classic);
 assert.equal(x.ctx.state.orders.OLD.owner,classic);
 assert.equal(x.loads,0);
 assert.equal(x.calls.length,0);
});
test('native archive requests require the verified same official binding and explicit allowlist',()=>{
 const license=read('CompanyLicense'),host=read('MainActivity'),protocol=read('ArchiveProtocol');
 assert.match(license,/OFFICIAL_REALM\.equals\(binding\.optString\("realm"\)\)/);
 assert.match(license,/put\("azione","scanner_archivio"\)/);
 assert.match(license,/put\("richiesta",ArchiveProtocol\.pickingRequest\(raw\)\)/);
 assert.match(license,/post\(OFFICIAL_ENDPOINT,request,ArchiveProtocol\.MAX_BYTES\)/);
 assert.match(license,/Boolean\.TRUE\.equals\(answer\.opt\("archivio_automatico"\)\)/);
 assert.match(license,/current\.scope\.equals\(webScope\)/);
 assert.match(host,/archiveCall\(body,webArchiveScope\)/);
 assert.match(host,/if\(newBinding\)\{[\s\S]{1,160}recreate\(\)/);
 assert.doesNotMatch(protocol,/case "import"|case "alias"/);
 assert.doesNotMatch(host,/JavascriptInterface public String (?:token|archiveScope|syncUrl)/);
 for(const visible of ['appVersion()','checkActivationUpdates'])assert.ok(host.includes(visible));
});
