// Read-only metadata; never infer purchase dates from sync/closure timestamps.
function orderMetadataRows(o){
 const addr=o.shippingAddress||o.shipping_address||o.address||{};
 const first=(...xs)=>xs.find(x=>typeof x==='string'&&x.trim())?.trim()||'';
 const joined=(...xs)=>xs.map(x=>typeof x==='string'?x.trim():'').filter(Boolean).join(' ');
 const shipping=first(typeof o.shipping==='string'?o.shipping:'',o.shippingMethod,o.shipping_method,o.carrier,o.shipping?.method);
 const destination=first(addr.name,addr.fullName,joined(addr.firstName,addr.lastName));
 const buyer=first(o.buyerName,o.buyer_name,o.customerName,o.customer_name,o.buyer?.name,joined(o.buyer?.firstName,o.buyer?.lastName));
 const address=joined(first(addr.address1,addr.street,addr.line1),first(addr.address2,addr.line2),first(addr.zip,addr.postalCode,addr.postal_code),addr.city,addr.province,first(addr.country,addr.countryCode));
 return [
  ['Data acquisto',first(o.orderDate,o.order_date,o.purchaseDate,o.purchase_date,o.createdAt)],
  ['Acquirente',buyer],['Destinatario',destination],['Indirizzo',address],
  ['Spedizione',shipping],['Tracking',first(o.tracking,o.trackingNumber,o.tracking_number)]
 ];
}
function orderMetadataMarkup(o){return '<div class="item" aria-label="Informazioni ordine">'+orderMetadataRows(o).map(([label,value])=>'<p><b>'+esc(label)+':</b> '+esc(value||'Non disponibile')+'</p>').join('')+'</div>';}
