
function filesTool(id){
 if(id==='file_locker'){
 html('<p>Create an encrypted copy. The original stays in place. If you lose the passphrase there is no recovery.</p><input type="file" id="source"><input type="password" id="password" autocomplete="off" placeholder="Passphrase · 12+ characters">')
 async function lock(encrypt){
 let token=session,f=$('source').files[0],pw=$('password').value;if(!f||f.size>(encrypt?20000000:20000044)||(!encrypt&&f.size<44)||pw.length<12)throw Error(encrypt?'Select a file up to 20 MB and enter a long passphrase':'Select a valid encrypted file and enter its passphrase')
 let bytes=new Uint8Array(await f.arrayBuffer()),salt=encrypt?crypto.getRandomValues(new Uint8Array(16)):bytes.slice(0,16),iv=encrypt?crypto.getRandomValues(new Uint8Array(12)):bytes.slice(16,28)
 let raw=await crypto.subtle.importKey('raw',new TextEncoder().encode(pw),'PBKDF2',false,['deriveKey'])
 let k=await crypto.subtle.deriveKey({name:'PBKDF2',salt,iterations:600000,hash:'SHA-256'},raw,{name:'AES-GCM',length:256},false,['encrypt','decrypt'])
 let opt={name:'AES-GCM',iv},out=encrypt?new Blob([salt,iv,await crypto.subtle.encrypt(opt,k,bytes)]):new Blob([await crypto.subtle.decrypt(opt,k,bytes.slice(28))])
 if(token===session&&toolForeground)writeFile(encrypt?f.name+'.tbx':f.name.replace(/\.tbx$/,''),'application/octet-stream',out)
 }
 button('Lock copy',()=>lock(true));button('Unlock copy',()=>lock(false));return}
 if(id==='pdf_editor'){
 html('<p>Select PDF files in merge order or extract a page range from one PDF. Maximum total 20 MB.</p><input id="docs" type="file" multiple accept="application/pdf"><input id="pages" placeholder="All pages or range e.g. 2-5">')
 button('Export PDF',async()=>{
 let token=session,files=Array.from($('docs').files),range=$('pages').value.trim();if(!window.PDFLib)await loadLib('pdf-lib.min');if(token!==session||!toolForeground)return;let pdf=await PDFLib.PDFDocument.create()
 if(!files.length||files.reduce((a,f)=>a+f.size,0)>20000000)throw Error('Check file size')
 for(let f of files){if(token!==session||!toolForeground)return;let doc=await PDFLib.PDFDocument.load(await f.arrayBuffer()),indices=doc.getPageIndices()
 if(range){if(files.length!==1||!/^\d+(?:-\d+)?$/.test(range))throw Error('Choose one PDF and enter a single page or page range, e.g. 2-5');let [a,b=a]=range.split('-').map(Number);if(!(Number.isInteger(a)&&Number.isInteger(b)&&a>=1&&b>=a&&b<=indices.length))throw Error('Check page range');indices=indices.slice(a-1,b)}
 for(let p of await pdf.copyPages(doc,indices))pdf.addPage(p)}
 let bytes=await pdf.save();if(token===session&&toolForeground)writeFile('pages.pdf','application/pdf',new Blob([bytes]))
 });return}
 let sheet=id==='spreadsheet',slides=id==='slides',ext=sheet?'ods':slides?'odp':'odt',kind=sheet?'spreadsheet':slides?'presentation':'text'
 html('<p>'+(sheet?'One row per line. Separate cells with tabs.':slides?'Separate slides with a blank line.':'Write or edit paragraphs.')+' Exports OpenDocument '+ext.toUpperCase()+'. Import plain text only.</p><input type="file" id="load"><textarea id="document" maxlength="150000"></textarea>')
 let e=$('document');e.value=localStorage[id]||'';e.oninput=()=>{localStorage[id]=e.value;notice('Draft saved')};$('load').onchange=async()=>{let token=session,f=$('load').files[0];if(f&&f.size<150000&&(/text|csv/.test(f.type)||/\.(txt|csv|tsv|md)$/i.test(f.name))){let contents=await f.text();if(token!==session||!toolForeground)return;e.value=contents;e.oninput()}else notice('Choose a text file below 150 KB')}
 if(sheet)button('Add cell',()=>{e.setRangeText('\t',e.selectionStart,e.selectionEnd,'end');e.focus()})
 button('Export '+ext.toUpperCase(),async()=>{
 let token=session;if(!window.fflate)await loadLib('fflate');if(token!==session||!toolForeground)return
 let xml=s=>s.replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;'),para=s=>'<text:p>'+xml(s)+'</text:p>'
 let mime='application/vnd.oasis.opendocument.'+kind
 let content=sheet?'<table:table table:name="Sheet1">'+e.value.split('\n').map(row=>'<table:table-row>'+row.split('\t').map(c=>'<table:table-cell office:value-type="string">'+para(c)+'</table:table-cell>').join('')+'</table:table-row>').join('')+'</table:table>':slides?e.value.split(/\n\n+/).map((s,i)=>'<draw:page draw:name="Slide'+i+'"><draw:frame svg:x="1cm" svg:y="1cm" svg:width="22cm" svg:height="14cm"><draw:text-box>'+s.split('\n').map(para).join('')+'</draw:text-box></draw:frame></draw:page>').join(''):e.value.split('\n').map(para).join('')
 let names=['office','text','table','drawing','svg-compatible'].map((n,i)=>'xmlns:'+['office','text','table','draw','svg'][i]+'="urn:oasis:names:tc:opendocument:xmlns:'+n+':1.0"').join(' ')
 let bytes=fflate.strToU8,zip=fflate.zipSync({'mimetype':[bytes(mime),{level:0}],'content.xml':bytes('<office:document-content '+names+' office:version="1.2"><office:body><office:'+kind+'>'+content+'</office:'+kind+'></office:body></office:document-content>'),'META-INF/manifest.xml':bytes('<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2"><manifest:file-entry manifest:full-path="/" manifest:media-type="'+mime+'"/><manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/></manifest:manifest>')})
 writeFile('toolbox.'+ext,mime,new Blob([zip]))
 })
}

