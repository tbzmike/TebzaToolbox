// Page-level PDF editing without rasterizing original pages. No cloud services.
function pdfWorkbench(){
 html('<p>Merge, extract, rearrange, rotate and mark PDF pages. Original files stay unchanged. Up to 20 MB and 250 pages.</p><input id="docs" type="file" multiple accept="application/pdf"><label>Quick extract (one PDF only)<input id="pages" placeholder="All pages or range e.g. 2-5"></label><div class="row" id="pdfOptions"></div><div id="pdfOrder"></div><details><summary>Text stamp and page numbering</summary><p>Adds text to each exported page; does not redact or erase content. Text stamp supports Latin characters.</p><input id="pdfStamp" maxlength="100" placeholder="Optional text stamp"><label>Stamp position<select id="pdfPosition"><option value="top">Top margin</option><option value="bottom">Bottom margin</option></select></label><label><input id="pdfNumbers" type="checkbox"> Add page numbers</label></details>')
 let documents=[],order=[],loaded=false,busy=false,revision=0
 const studio=pdfAnnotationStudio(()=>order,row=>documents[row.i].doc,show);
 const loadButton=button('Inspect pages',async()=>{if(busy)return;busy=true;sync();try{await readDocs();show()}finally{busy=false;sync()}});$('pdfOptions').append(loadButton)
 const reset=button('Reset order',()=>{if(!loaded||busy)return;if(order.some(r=>r.marks?.length)&&!confirm('Reset rotations, order and all marks?'))return;studio.reset();order=documents.flatMap((d,i)=>d.doc.getPageIndices().map(p=>({i,p,turn:0})));show()});$('pdfOptions').append(reset)
 const exportButton=button('Export PDF',async()=>{if(busy)return;let token=session,rev=revision;busy=true;sync();try{
  if(!loaded)await readDocs();if(token!==session||rev!==revision||!toolForeground)return
  let range=$('pages').value.trim(),rows=order.slice()
  if(range){if(documents.length!==1||!/^\d+(?:-\d+)?$/.test(range))throw Error('Choose one PDF and enter a single page or page range, e.g. 2-5');let [a,b=a]=range.split('-').map(Number);if(!(Number.isInteger(a)&&Number.isInteger(b)&&a>=1&&b>=a&&b<=documents[0].doc.getPageCount()))throw Error('Check page range');rows=rows.filter(r=>r.p>=a-1&&r.p<b)}
  if(!rows.length)throw Error('Keep at least one page')
  let stamp=$('pdfStamp').value.trim(),numbers=$('pdfNumbers').checked,position=$('pdfPosition').value
  let pdf=await PDFLib.PDFDocument.create(),font=stamp||numbers||rows.some(r=>r.marks?.some(m=>m.kind==='text'))?await pdf.embedFont(PDFLib.StandardFonts.Helvetica):null;if(stamp)font.encodeText(stamp)
  for(let k=0;k<rows.length;k++){if(token!==session||rev!==revision||!toolForeground)return;let r=rows[k],source=documents[r.i].doc,[page]=await pdf.copyPages(source,[r.p]);pdf.addPage(page)
   // Stamps orient relative to the original page coordinate system; rotation
   // is applied to that page, including the stamps, on export.
   if(font){let w=page.getWidth(),h=page.getHeight();if(stamp){let size=Math.min(11,(w-12)/Math.max(1,font.widthOfTextAtSize(stamp,1)));if(size<3)throw Error('Stamp too long for this page');page.drawText(stamp,{x:6,y:position==='top'?h-size-6:6,size,font,color:PDFLib.rgb(.2,.2,.2),opacity:.8})}
    if(numbers){let text=String(k+1)+' / '+rows.length,size=Math.min(10,h/10),tw=font.widthOfTextAtSize(text,size);page.drawText(text,{x:Math.max(2,w-tw-6),y:stamp&&position==='bottom'?size+8:6,size,font,color:PDFLib.rgb(.2,.2,.2)})}}
   if(r.turn)page.setRotation(PDFLib.degrees((page.getRotation().angle+r.turn)%360));PdfMarks.render(page,r.marks,font,PDFLib)
  }
  let bytes=await pdf.save();if(token===session&&rev===revision&&toolForeground){writeFile('pages.pdf','application/pdf',new Blob([bytes]));notice(rows.length+' pages ready','Original PDFs unchanged')}
 }finally{if(token===session){busy=false;sync()}}})
 function sync(){loadButton.disabled=exportButton.disabled=busy;reset.disabled=busy||!loaded;$('docs').disabled=busy;for(let b of $('pdfOrder').querySelectorAll('button'))b.disabled=busy||b.dataset.boundary==='yes';studio.sync();$('pdfStudio').inert=busy}
 function show(){let root=$('pdfOrder');root.replaceChildren();if(!loaded)return
  let title=document.createElement('p');title.textContent=order.length+' pages in export order';root.append(title)
  order.forEach((r,index)=>{let row=document.createElement('div');row.className='pdf-page-row';let t=document.createElement('button');t.setAttribute('aria-label','Preview page '+(index+1));t.onclick=()=>studio.review(r);t.textContent=(index+1)+'. '+documents[r.i].name+' · page '+(r.p+1)+(r.turn?' · '+r.turn+'°':'')+(r.marks?.length?' · '+r.marks.length+' marks':'');row.append(t)
   for(let [name,op] of [['↑','up'],['↓','down'],['↻','rotate'],['×','remove']]){let b=document.createElement('button');b.textContent=name;b.setAttribute('aria-label',op+' page '+(index+1));if(op==='up'&&index===0||op==='down'&&index===order.length-1)b.dataset.boundary='yes';b.onclick=()=>{if(busy)return;if(op==='remove'){if(r.marks?.length&&!confirm('Remove this page and its marks?'))return;order.splice(index,1);studio.remove(r)}else if(op==='rotate'){r.turn=(r.turn+90)%360;studio.rotate(r)}else{let n=index+(op==='up'?-1:1);if(n>=0&&n<order.length)[order[index],order[n]]=[order[n],order[index]]}show()};row.append(b)}root.append(row)})
  sync()
 }
 async function readDocs(){
  let token=session,rev=revision,files=Array.from($('docs').files);if(!files.length||files.reduce((n,f)=>n+f.size,0)>20000000)throw Error('Select PDFs with total size up to 20 MB')
  if(!window.PDFLib)await loadLib('pdf-lib.min');let next=[],count=0
  for(let f of files){if(token!==session||rev!==revision||!toolForeground)return;let doc=await PDFLib.PDFDocument.load(await f.arrayBuffer());count+=doc.getPageCount();if(count>250)throw Error('Maximum 250 pages per batch');next.push({name:f.name,doc})}
  if(token!==session||rev!==revision||!toolForeground)return;studio.reset();documents=next;order=next.flatMap((d,i)=>d.doc.getPageIndices().map(p=>({i,p,turn:0})));loaded=true
 }
 $('docs').onchange=()=>{revision++;loaded=false;documents=[];order=[];studio.reset();show();sync()}
 cleanup.push(()=>{revision++;documents=[];order=[];loaded=false})
 sync();notice('Choose PDFs')
}
