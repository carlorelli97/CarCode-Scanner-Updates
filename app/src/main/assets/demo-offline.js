/* Offline demo only. All records and connection indicators are fictional. */
(function(){
 const products=[
  {sku:'DEMO-TS-BIANCO-M',title:'T-shirt girocollo cotone',variant:'Bianco / M',ean:'2000000000015',color:'#f4f5f7',kind:'shirt',location:'Cotone · A01'},
  {sku:'DEMO-TS-NERO-L',title:'T-shirt girocollo cotone',variant:'Nero / L',ean:'2000000000022',color:'#242b36',kind:'shirt',location:'Cotone · A02'},
  {sku:'DEMO-MAG-BLU-XL',title:'Maglia lana girocollo',variant:'Blu / XL',ean:'2000000000039',color:'#344d83',kind:'shirt',location:'Lana · B01'},
  {sku:'DEMO-CAL-GRIGIO',title:'Calze cotone',variant:'Grigio / 40-46',ean:'2000000000046',color:'#98a0aa',kind:'sock',location:'Calze · C03'},
  {sku:'DEMO-SLIP-NERO-5',title:'Slip uomo cotone',variant:'Nero / 5',ean:'2000000000053',color:'#30343c',kind:'brief',location:'Intimo · D02'}
 ];
 const orderSpecs=[
  ['DEMO-1001','Mario Esempio','Milano','Standard',[[0,2],[1,1]]],
  ['DEMO-1002','Anna Esempio','Roma','Prime',[[2,1],[3,3]]],
  ['DEMO-1003','Luca Esempio','Napoli','Standard',[[0,1],[4,2]]],
  ['DEMO-1004','Luca Esempio','Napoli','Standard',[[1,1]]],
  ['DEMO-1005','Giulia Esempio','Torino','Standard',[[3,2]]],
  ['DEMO-1006','Paolo Esempio','Palermo','Prime',[[2,2],[4,1]]]
 ];
 function seed(){
  config=null;localStorage.removeItem('carcode-sync');
  const now=new Date().toISOString();
  state={catalog:{},orders:{},history:[],current:null,operator:'Operatore demo',expired:[]};
  for(const p of products)state.catalog[p.sku]={variant:p.variant,ean:p.ean};
  for(const [id,buyer,city,channel,items] of orderSpecs){
   state.orders[id]={receivedAt:now,orderDate:now,buyerName:buyer,shippingMethod:'Corriere demo',shippingAddress:{name:buyer,address1:'Via Esempio 1 (fittizia)',city,country:'Italia'},prime:channel==='Prime',lines:items.map(([i,qty],j)=>{const p=products[i];return {...p,qty,done:0,prime:channel==='Prime',alerts:id==='DEMO-1003'&&j===0?'DOPPIO ORDINE [DEMO-1004]':id==='DEMO-1004'&&j===0?'DOPPIO ORDINE [DEMO-1003]':channel==='Prime'?'PRIME':''};})};
  }
  $('operator').value=state.operator;operatorText();setup.open=false;save();localStorage.setItem('carcode-demo-seeded','1');
  detailId=null;lookupCode='';packing=true;autoPack25=true;orderFilter25='all';tab('scan');
 }
 // Draw local product illustrations; no network or external product link.
 productMediaMarkup=function(l,id){
  const p=products.find(x=>x.sku===l.sku);if(!p)return '<div class="muted">Foto demo non disponibile</div>';
  const shape=p.kind==='sock'?'<path d="M43 18h29v46l-23 24H26V71l17-15Z"/>':p.kind==='brief'?'<path d="M20 35h80L86 72 67 90H53L34 72Z"/>':'<path d="M44 19 25 26 10 49 33 63 38 52v54h44V52l5 11 23-14-15-23-19-7q-16 16-32 0Z"/>';
  const svg='<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 120"><rect width="120" height="120" rx="10" fill="#e1e6ee"/><g fill="'+p.color+'" stroke="#778394" stroke-width="1.5">'+shape+'</g></svg>';
  const uri='data:image/svg+xml,'+encodeURIComponent(svg);
  return '<div class="product-media"><div class="media-photo"><img src="'+uri+'" alt="Illustrazione prodotto demo" onclick="this.style.maxHeight=this.style.maxHeight===\'none\'?\'128px\':\'none\'"></div><small>Illustrazione demo</small></div>';
 };
 const banner=document.createElement('div');banner.style.cssText='padding:10px 16px;background:#64451a;color:#fff1c6;font-size:13px;font-weight:700';banner.textContent='DEMO OFFLINE · Windows simulato · Nessun dato reale';document.querySelector('header').after(banner);
 const oldRender=render;render=function(){oldRender();statusTag.textContent='DEMO';statusTag.style.color='#ffd078';hint.hidden=true;$('dashStatus').textContent='Windows DEMO · Collegato (simulazione)';};
 refreshStatus25=function(){if($('dashStatus'))$('dashStatus').textContent='Windows DEMO · Collegato (simulazione)';};
 document.querySelector('header small').textContent='PREPARAZIONE ORDINI · 3.0 DEMO';
 syncDetails.hidden=true;const updates=$('checkUpdates').closest('details');if(updates)updates.hidden=true;
 // Hide import/real configuration; keep search, camera and packing workflow.
 for(const d of settings.querySelectorAll('details'))if(d.querySelector('#orderFile'))d.hidden=true;
 const tools=document.createElement('div');tools.className='panel';tools.innerHTML='<h2>Prova senza Windows</h2><p>Ordini e prodotti inventati. Usa la fotocamera con barcode di prova o inserisci questi codici manualmente.</p><div id="demoCodes"></div><button id="demoReset" class="wide">Ripristina i 6 ordini demo</button>';
 settings.prepend(tools);
 $('demoCodes').innerHTML='<p>Ordini: '+orderSpecs.map(o=>o[0]).join(' · ')+'</p>'+products.map(p=>'<p><b>'+esc(p.variant)+'</b><br>'+esc(p.sku)+'<br>EAN: '+esc(p.ean)+'</p>').join('');
 $('demoReset').onclick=()=>{if(confirm('Ripristinare tutti i dati fittizi?'))seed();};
 const syncDemo=()=>{render();notify('Windows demo sincronizzato (simulazione)',true);};
 $('dashSync').onclick=syncDemo;
 $('refreshSync').onclick=syncDemo;
 const renderWithSync=render;render=function(){renderWithSync();$('refreshSync').disabled=false;};
 window.cameraRefresh=()=>window.CarCodeNative?.cameraSyncStatus('Windows DEMO · Simulazione offline');
 if(!localStorage.getItem('carcode-demo-seeded'))seed();else{config=null;localStorage.removeItem('carcode-sync');render();}
})();