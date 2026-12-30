const PdfMarks=(()=>{
 function box(page){let b=page.getCropBox(),r=((page.getRotation().angle%360)+360)%360;if(![0,90,180,270].includes(r)||![b.x,b.y,b.width,b.height].every(Number.isFinite)||b.width<=0||b.height<=0)throw Error('Unsupported page geometry');return {...b,r,w:r%180===0?b.width:b.height,h:r%180===0?b.height:b.width}}
 function point(b,{x,y}){const [u,v]=b.r===0?[x,1-y]:b.r===90?[y,x]:b.r===180?[1-x,y]:[1-y,1-x];return {x:b.x+u*b.width,y:b.y+v*b.height}}
 function clamp(p){return {x:Math.min(1,Math.max(0,p.x)),y:Math.min(1,Math.max(0,p.y))}}
 function render(page,marks,font,lib){
  if(!marks?.length)return;
  let b=box(page),short=Math.min(b.w,b.h),colors=m=>lib.rgb(...m.color.match(/\w\w/g).map(s=>parseInt(s,16)/255));
  for(let m of marks){let color=colors(m),width=short*m.width,pts=m.points,first=point(b,pts[0]);
   if(m.kind==='pen'){page.drawCircle({...first,size:width/2,color});for(let i=1;i<pts.length;i++)page.drawLine({start:point(b,pts[i-1]),end:point(b,pts[i]),thickness:width,color,lineCap:lib.LineCapStyle.Round})}
   if(m.kind==='highlight'||m.kind==='box'){let z=point(b,pts[1]),r={x:Math.min(first.x,z.x),y:Math.min(first.y,z.y),width:Math.abs(first.x-z.x),height:Math.abs(first.y-z.y)};if(r.width&&r.height)page.drawRectangle({...r,...(m.kind==='highlight'?{color,opacity:.28}:{borderColor:color,borderWidth:width})})}
   if(m.kind==='text')page.drawText(m.text,{...first,size:short*m.width,font,color,rotate:lib.degrees(b.r-(m.angle||0))})
  }
 }
 function rotate(m){m.points=m.points.map(p=>({x:1-p.y,y:p.x}));m.angle=((m.angle||0)+90)%360}
 return {box,point,clamp,render,rotate}
})();
if(typeof module!=='undefined')module.exports=PdfMarks;
let pdfPreviewSerial=0;
function pdfAnnotationStudio(getRows,getDoc,notifyChange){
 const el=document.createElement('div');el.id='pdfStudio';el.hidden=true;el.className='pdfStudio';
 el.innerHTML='<div class="row"><button id="pdfPrev">‹ Page</button><strong id="pdfPageTitle"></strong><button id="pdfNext">Page ›</button></div><div class="pdfStage"><canvas id="pdfCanvas" aria-label="PDF page drawing area"></canvas></div><p id="pdfPreviewStatus" role="status"></p><div id="pdfTools" hidden><div class="row"><button data-mark="pen">Pen</button><button data-mark="highlight">Highlight</button><button data-mark="box">Box</button><button data-mark="text">Text</button></div><div class="row"><label>Colour<input id="pdfInk" type="color" value="#2347d4"></label><label>Size<input id="pdfWidth" type="range" min="1" max="12" value="3"></label></div><label id="pdfTextLabel" hidden>Text (Latin characters)<input id="pdfText" maxlength="100" placeholder="Type, then tap the page"></label><div class="row"><button id="pdfUndo">Undo</button><button id="pdfRedo">Redo</button><button id="pdfClear">Clear marks</button></div><p>Marks flatten into the exported copy. Highlighting does not redact text.</p></div>';
 $('pdfOrder').after(el);
 let selected=null,preview=null,pending=null,drawing=null,mode='pen',redo=new Map();
 const canvas=$('pdfCanvas'),ctx=canvas.getContext('2d'),status=$('pdfPreviewStatus'),index=()=>getRows().indexOf(selected);
 function sync(){let ok=!!selected&&!!preview&&!pending;canvas.style.pointerEvents=ok?'auto':'none';$('pdfTools').hidden=!ok;$('pdfUndo').disabled=!ok||!selected.marks?.length;$('pdfRedo').disabled=!ok||!redo.get(selected)?.length;$('pdfClear').disabled=$('pdfUndo').disabled;$('pdfPrev').disabled=index()<=0;$('pdfNext').disabled=index()<0||index()>=getRows().length-1;$('pdfPageTitle').textContent='Page '+(index()+1)+' / '+getRows().length}
 function reset(){selected=preview=pending=drawing=null;redo.clear();canvas.width=canvas.height=1;el.hidden=true}
 function redraw(){if(!preview||!selected)return;ctx.drawImage(preview,0,0,canvas.width,canvas.height);let w=canvas.width,h=canvas.height,small=Math.min(w,h);ctx.lineJoin=ctx.lineCap='round';
  for(let m of [...(selected.marks||[]),...(drawing?[drawing]:[])]){
   const [a,z]=m.points;let sx=a.x*w,sy=a.y*h,ex=(z?.x??a.x)*w,ey=(z?.y??a.y)*h;ctx.lineWidth=Math.max(1,m.width*small);ctx.strokeStyle=ctx.fillStyle=m.color;
   if(m.kind==='pen'){ctx.beginPath();ctx.arc(sx,sy,ctx.lineWidth/2,0,Math.PI*2);ctx.fill();ctx.beginPath();ctx.moveTo(sx,sy);for(const p of m.points.slice(1))ctx.lineTo(p.x*w,p.y*h);ctx.stroke()}
   if(m.kind==='highlight'){ctx.globalAlpha=.28;ctx.fillRect(sx,sy,ex-sx,ey-sy);ctx.globalAlpha=1}
   if(m.kind==='box')ctx.strokeRect(sx,sy,ex-sx,ey-sy);
   if(m.kind==='text'){ctx.save();ctx.translate(sx,sy);ctx.rotate((m.angle||0)*Math.PI/180);ctx.font=(small*m.width)+'px Arial';ctx.fillText(m.text,0,0);ctx.restore()}
  }
 }
 async function review(row){
  if(!getRows().includes(row))return;pending=String(++pdfPreviewSerial);const request=pending,token=session;selected=row;preview=drawing=null;canvas.width=canvas.height=1;el.hidden=false;status.textContent='Rendering page locally…';sync();el.scrollIntoView({block:'start',behavior:'smooth'});
  const valid=()=>token===session&&request===pending&&toolForeground&&selected===row;
  const fail=m=>{if(valid()){pending=null;status.textContent=m;sync()}};
  if(!N.previewPdf){fail('Preview is available in the Android app. Page editing and export remain available.');return}
  try{let pdf=await PDFLib.PDFDocument.create(),[page]=await pdf.copyPages(getDoc(row),[row.p]);pdf.addPage(page);page.setRotation(PDFLib.degrees((page.getRotation().angle+row.turn)%360));PdfMarks.box(page);
   let blob=new Blob([await pdf.save()],{type:'application/pdf'});if(blob.size>20000000)throw Error('Page exceeds preview limit');if(!valid())return;
   let reader=new FileReader();reader.onerror=()=>fail('Could not load page');reader.onload=()=>{if(valid())N.previewPdf(request,reader.result.split(',')[1])};reader.readAsDataURL(blob)
  }catch(e){fail(e.message||'Preview unavailable')}
 }
 window.pdfPreviewResult=(id,uri,message)=>{
  if(current?.id!=='pdf_editor'||id!==pending||!toolForeground||!selected)return;
  if(message||!uri.startsWith('data:image/png;base64,')){pending=null;status.textContent=message||'Preview unavailable';sync();return}
  let image=new Image();image.onload=()=>{if(id!==pending||!toolForeground||!selected)return;pending=null;preview=image;canvas.width=image.width;canvas.height=image.height;status.textContent='Draw directly on this page.';redraw();sync()};image.onerror=()=>{if(id===pending){pending=null;status.textContent='Could not display page';sync()}};image.src=uri
 };
 const point=e=>{let r=canvas.getBoundingClientRect();return PdfMarks.clamp({x:(e.clientX-r.left)/r.width,y:(e.clientY-r.top)/r.height})};
 function changed(){redraw();sync();notifyChange()}
 function add(m){selected.marks=selected.marks||[];if(selected.marks.length>=100)return;selected.marks.push(m);redo.delete(selected);changed()}
 canvas.onpointerdown=e=>{
  if(!preview||pending||drawing||!selected)return;e.preventDefault();if((selected.marks||[]).length>=100){status.textContent='100 marks per page limit.';return}
  let p=point(e),size=Number($('pdfWidth').value),m={kind:mode,color:mode==='highlight'?'#ffdc44':$('pdfInk').value,width:mode==='text'?(size+7)/450:size/420,points:[p],angle:0};
  if(mode==='text'){let value=$('pdfText').value.trim();if(!value||!/^[\x20-\x7E\xA0-\xFF]+$/.test(value)){status.textContent='Enter supported Latin text first.';return}m.text=value;add(m);return}
  if(mode!=='pen')m.points.push(p);drawing=m;canvas.setPointerCapture(e.pointerId);redraw()
 };
 canvas.onpointermove=e=>{if(!drawing||!canvas.hasPointerCapture(e.pointerId))return;let p=point(e);if(drawing.kind!=='pen')drawing.points[1]=p;else if(drawing.points.length<1000){let last=drawing.points[drawing.points.length-1];if(Math.hypot(p.x-last.x,p.y-last.y)>.0015)drawing.points.push(p)}redraw()};
 canvas.onpointerup=e=>{if(!drawing)return;let m=drawing;drawing=null;if(m.kind!=='pen')m.points[1]=point(e);add(m)};
 canvas.onpointercancel=canvas.onlostpointercapture=()=>{if(drawing){drawing=null;redraw()}};
 $('pdfPrev').onclick=()=>{if(index()>0)review(getRows()[index()-1])};$('pdfNext').onclick=()=>{if(index()<getRows().length-1)review(getRows()[index()+1])};
 for(let b of $('pdfTools').querySelectorAll('[data-mark]'))b.onclick=()=>{mode=b.dataset.mark;for(let k of $('pdfTools').querySelectorAll('[data-mark]')){k.classList.toggle('on',k===b);k.setAttribute('aria-pressed',String(k===b))}$('pdfTextLabel').hidden=mode!=='text';$('pdfInk').disabled=mode==='highlight'};
 $('pdfTools').querySelector('[data-mark=pen]').click();
 $('pdfUndo').onclick=()=>{if(selected?.marks?.length){let stack=redo.get(selected)||[];stack.push(selected.marks.pop());redo.set(selected,stack);changed()}};
 $('pdfRedo').onclick=()=>{let stack=redo.get(selected);if(stack?.length){selected.marks.push(stack.pop());changed()}};
 $('pdfClear').onclick=()=>{if(selected?.marks?.length&&confirm('Clear all marks on this page?')){selected.marks=[];redo.delete(selected);changed()}};
 onLive(()=>{if(pending){pending=null;status.textContent='Preview paused. Tap page to retry.';sync()}drawing=null},()=>redraw());
 cleanup.push(()=>{reset();window.pdfPreviewResult=null});
 return {review,reset,sync,selected:()=>selected,rotate(row){for(let m of [...(row.marks||[]),...(redo.get(row)||[])])PdfMarks.rotate(m);if(row===selected)review(row)},remove(row){redo.delete(row);if(row===selected)reset()}}
}
