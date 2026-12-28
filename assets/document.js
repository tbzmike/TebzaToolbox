// Geometry and enhancement are isolated in document-geometry.js; this file owns
// the viewport and the explicit, offline capture/review lifecycle.
if(typeof module!=='undefined')module.exports=require('./document-geometry.js')
function documentTool(){
 html('<div class="docPreview" id="docPreview"><div class="docSurface" id="docLiveView"><video id="docVideo" muted autoplay playsinline></video><canvas id="docOverlay" aria-hidden="true"></canvas></div></div><div id="docResult" hidden><div class="docPreview" id="docEdit"><div class="docSurface" id="docEditView"><canvas id="docImage"></canvas><canvas id="docCorners" hidden></canvas></div></div><label id="docFilterLabel">Filter<select id="docFilter"><option value="color">Enhanced colour</option><option value="original">Original colour (straightened)</option><option value="gray">Enhanced grayscale</option><option value="bw">Black and white</option></select></label></div><p id="docHint" role="status" aria-live="polite">Position the whole document in the camera.</p><div class="row" id="docActions"></div>')
 const v=$('docVideo'),preview=$('docPreview'),liveView=$('docLiveView'),overlay=$('docOverlay'),result=$('docResult'),editPreview=$('docEdit'),editView=$('docEditView'),image=$('docImage'),edit=$('docCorners'),filter=$('docFilter'),hint=$('docHint'),actions=$('docActions'),toolBody=$('body')
 let wanted=true,opening=false,req=0,timer=null,track=null,stable=0,miss=0,raw=null,rectified=null,corners=null,detected=null,editing=false,drag=-1,working=false,epoch=0,turned=0,trackMethod='',trackConf=0,frameTime=0,cameraInfo=''
 const small=document.createElement('canvas'),smallCtx=small.getContext('2d',{willReadFrequently:true})
 function add(id,title,fn){let b=button(title,fn);b.id=id;actions.append(b);return b}
 const start=add('cameraStart','Start camera',()=>{wanted=true;return begin()})
 const capture=add('docCapture','● Capture document',async()=>{try{await take()}catch(e){working=false;if(current?.id==='camera_scanner'&&toolForeground){hint.textContent='Capture could not finish. Tap Capture document to retry.';notice('Capture failed',e.message);sync();if(v.srcObject&&!raw&&!timer)timer=setTimeout(tick,250)}throw e}})
 capture.setAttribute('aria-label','Capture document')
 const stop=add('docStop','Stop',()=>{wanted=false;halt();hint.textContent='Camera stopped. Start again when ready.'})
 const retry=add('docRetake','Retake',()=>{working=false;raw=rectified=corners=detected=null;turned=0;editing=false;image.width=image.height=edit.width=edit.height=1;wanted=true;sync();return begin()})
 const adjust=add('docAdjust','Adjust corners',()=>{editing=true;showCorners();sync()}),apply=add('docApply','Apply crop',()=>{if(!DocumentScan.valid(corners))throw Error('Place the four handles around the page.');editing=false;turned=0;return render(true)})
 const reset=add('docReset','Keep full image',()=>{corners=DocumentScan.full();editing=false;turned=0;return render(true)})
 const auto=add('docAuto','Detected edges',()=>{corners=(detected||DocumentScan.full()).map(p=>({...p}));showCorners()})
 const rotate=add('docRotate','Rotate 90°',()=>{turned=(turned+1)%4;return render(false)})
 const save=add('docSave','Save JPG',()=>{if(!working&&!editing&&raw){let token=session;image.toBlob(b=>{if(b&&raw&&toolForeground&&token===session)writeFile('picture.jpg','image/jpeg',b)},'image/jpeg',.97)}})
 save.setAttribute('aria-label','Save image')
 const pdf=add('docPdf','Save PDF',async()=>{if(working||editing||!raw)return;const token=session,jpg=image.toDataURL('image/jpeg',.96),w=image.width,h=image.height;if(!window.PDFLib)await loadLib('pdf-lib.min');if(token!==session||!toolForeground)return;let doc=await PDFLib.PDFDocument.create(),img=await doc.embedJpg(jpg);let scale=Math.min(1,842/Math.max(w,h));doc.addPage([w*scale,h*scale]).drawImage(img,{x:0,y:0,width:w*scale,height:h*scale});let bytes=await doc.save();if(token===session&&toolForeground)writeFile('scan.pdf','application/pdf',new Blob([bytes],{type:'application/pdf'}))})
 function fit(stage,surface,w,h){
  if(stage.hidden||!w||!h)return;let maxW=stage.clientWidth,maxH=stage.clientHeight;if(!maxW||!maxH)return
  let scale=Math.min(maxW/w,maxH/h);surface.style.width=Math.max(1,Math.floor(w*scale))+'px';surface.style.height=Math.max(1,Math.floor(h*scale))+'px'
 }
 function size(){
  if(current?.id!=='camera_scanner')return
  let h=Math.min(innerHeight,window.visualViewport?.height||innerHeight);app.style.setProperty('--scannerH',Math.max(220,Math.floor(h))+'px')
  if(!raw)fit(preview,liveView,v.videoWidth||4,v.videoHeight||3)
  else fit(editPreview,editView,image.width||1,image.height||1)
 }
 let observer=new ResizeObserver(size);observer.observe(toolBody);observer.observe(preview);observer.observe(editPreview)
 window.visualViewport?.addEventListener('resize',size);window.addEventListener('resize',size)
 function sync(){
  let reviewing=!!raw;preview.hidden=reviewing;result.hidden=!reviewing;start.hidden=reviewing||opening||!!v.srcObject;capture.hidden=reviewing;capture.disabled=!v.videoWidth||!v.srcObject||working;stop.hidden=reviewing||(!v.srcObject&&!opening);stop.disabled=working;retry.hidden=!reviewing;retry.disabled=working
  adjust.hidden=!reviewing||editing;apply.hidden=!reviewing||!editing;reset.hidden=!reviewing||!editing;auto.hidden=!reviewing||!editing||!detected;rotate.hidden=save.hidden=pdf.hidden=!reviewing||editing
  filter.parentElement.hidden=editing||!reviewing;filter.disabled=working;adjust.disabled=rotate.disabled=save.disabled=pdf.disabled=apply.disabled=reset.disabled=auto.disabled=working
  actions.classList.toggle('reviewing',reviewing);actions.classList.toggle('editing',editing);size()
 }
 function halt(){
  req++;opening=false;clearTimeout(timer);timer=null
  if(v.srcObject){v.srcObject.getTracks().forEach(t=>t.stop());v.srcObject=null}
  track=null;stable=0;miss=0;overlay.width=overlay.height=1;sync()
 }
 function smallImage(source,w,h,size){
  let s=Math.min(1,size/Math.max(w,h));small.width=Math.max(20,Math.round(w*s));small.height=Math.max(20,Math.round(h*s));smallCtx.drawImage(source,0,0,small.width,small.height);return smallCtx.getImageData(0,0,small.width,small.height)
 }
 const closeCorners=(a,b,limit)=>!!a&&!!b&&a.every((p,i)=>Math.hypot(p.x-b[i].x,p.y-b[i].y)<limit)
 function outline(canvas,q,handles=false,solid=true){
  let ctx=canvas.getContext('2d'),w=canvas.width,h=canvas.height;ctx.clearRect(0,0,w,h);if(!q)return
  // Match canvas thickness/handles to the actual on-screen surface, not camera resolution.
  let scale=w/Math.max(1,canvas.clientWidth),line=Math.max(3,2.5*scale)
  ctx.strokeStyle=solid?'#21f1bd':'#f6bb4d';ctx.fillStyle=solid?'#20f1bd1c':'#f6bb4d14';ctx.lineJoin='round';ctx.lineWidth=line;ctx.setLineDash(solid?[]:[line*2,line*2]);ctx.beginPath();q.forEach((p,i)=>i?ctx.lineTo(p.x*w,p.y*h):ctx.moveTo(p.x*w,p.y*h));ctx.closePath();ctx.fill();ctx.stroke();ctx.setLineDash([])
  if(handles)q.forEach(p=>{ctx.beginPath();ctx.fillStyle='#21f1bd';ctx.strokeStyle='#113a38';ctx.arc(p.x*w,p.y*h,Math.max(10,12*scale),0,Math.PI*2);ctx.fill();ctx.stroke()})
 }
 function tick(){
  timer=null;
  if(!v.srcObject||!v.videoWidth||!toolForeground||raw)return
  const w=v.videoWidth,h=v.videoHeight,scale=Math.min(1,1000/Math.max(w,h)),ow=Math.round(w*scale),oh=Math.round(h*scale)
  if(overlay.width!==ow||overlay.height!==oh){overlay.width=ow;overlay.height=oh;size()}
  // Wait until the frame dimensions and a real video frame exist; never wait for
  // the confidence detector to enable the shutter.
  capture.disabled=working||v.readyState<2
  let started=performance.now(),hit=null
  try{hit=DocumentScan.detect(smallImage(v,w,h,256))}catch{}
  if(hit&&hit.corners&&DocumentScan.valid(hit.corners)){
   const q=hit.corners;stable=closeCorners(track,q,.047)?stable+1:1
   track=closeCorners(track,q,.13)?track.map((p,i)=>({x:p.x*.22+q[i].x*.78,y:p.y*.22+q[i].y*.78})):q
   trackMethod=hit.method;trackConf=hit.confidence;frameTime=performance.now();miss=0
  }else{stable=0;if(++miss>=2)track=null}
  outline(overlay,track,false,stable>=2)
  hint.textContent=track&&stable>=2?'Camera active · Page edges found. Tap Capture document.':track?'Camera active · Checking page edges. You can capture now.':'Camera active · Position all four edges. Capture any time for manual crop.'
  // Serialized timers, never concurrent analysis. Slow devices get time to render.
  timer=setTimeout(tick,Math.max(180,Math.min(600,(performance.now()-started)*2.4)))
 }
 async function begin(){
  if(!wanted||!toolForeground||opening||raw||v.srcObject)return
  let token=++req,tool=session;opening=true;sync();hint.textContent='Opening camera…'
  try{let stream=await media({video:{facingMode:{ideal:'environment'},width:{ideal:3840},height:{ideal:2160}}},true)
   if(token!==req||tool!==session||!toolForeground||!wanted||raw){stream.getTracks().forEach(t=>t.stop());return}
   v.srcObject=stream;await v.play();if(token!==req||tool!==session||!toolForeground)return
   for(let t of stream.getTracks())t.addEventListener('ended',()=>{if(v.srcObject===stream){wanted=false;halt();hint.textContent='Camera stopped. Tap Start camera to retry.'}})
   opening=false;sync();tick();notice('Camera active','Offline live document detection')
  }catch(e){if(token!==req||tool!==session)return;wanted=false;halt();let text=e.name==='NotAllowedError'?'Camera access denied':'Camera unavailable';notice(text,'Tap Start camera to retry.');hint.textContent=text+' · Tap Start camera to retry.'}
 }
 function snapshot(source,w,h){
  // Preserve actual camera frame resolution. Bound pathological high-megapixel
  // streams to 12 MP/4000 px so a mobile renderer is not killed by several copies.
  let s=Math.min(1,Math.sqrt(12000000/(w*h)),4000/Math.max(w,h)),canvas=document.createElement('canvas')
  canvas.width=Math.max(2,Math.round(w*s));canvas.height=Math.max(2,Math.round(h*s));canvas.getContext('2d',{willReadFrequently:true}).drawImage(source,0,0,canvas.width,canvas.height);return canvas
 }
 async function take(){
  if(working||!v.srcObject||!v.videoWidth||!toolForeground||v.readyState<2)return
  working=true;sync();hint.textContent='Capturing full camera image…';clearTimeout(timer);timer=null
  const token=session,ticket=req,wasTrack=track?.map(p=>({...p})),wasStable=stable,wasTime=frameTime,wasConf=trackConf,wasMethod=trackMethod
  let canvas=snapshot(v,v.videoWidth,v.videoHeight),photoUsed=false
  // A still-photo API is optional on Android WebView. If available, use its
  // highest ordinary image resolution; failure or delay keeps the camera frame.
  try{
   const currentTrack=v.srcObject.getVideoTracks()[0]
   if(typeof ImageCapture==='function'&&currentTrack){
    let ic=new ImageCapture(currentTrack),caps=await Promise.race([ic.getPhotoCapabilities(),new Promise((_,reject)=>setTimeout(()=>reject(Error('Still capabilities timeout')),450))])
    let maxW=caps?.imageWidth?.max,maxH=caps?.imageHeight?.max
    if(!(maxW>0&&maxH>0))throw Error('Still resolution unavailable')
    let fit=Math.min(1,Math.sqrt(12000000/(maxW*maxH)),4000/Math.max(maxW,maxH)),snap=(v,r)=>Math.max(r.min||1,Math.min(r.max,Math.floor((v-(r.min||0))/Math.max(1,r.step||1))*Math.max(1,r.step||1)+(r.min||0)))
    let opts={imageWidth:snap(maxW*fit,caps.imageWidth),imageHeight:snap(maxH*fit,caps.imageHeight)}
    if(opts.imageWidth*opts.imageHeight>12000000)throw Error('Still image too large')
    let blob=await Promise.race([ic.takePhoto(opts),new Promise((_,reject)=>setTimeout(()=>reject(Error('Still capture timeout')),1800))])
    if(blob&&token===session&&ticket===req&&toolForeground){let bitmap=await createImageBitmap(blob);if(bitmap.width*bitmap.height>canvas.width*canvas.height){let candidate=snapshot(bitmap,bitmap.width,bitmap.height);canvas.width=canvas.height=1;canvas=candidate;photoUsed=true}bitmap.close()}
   }
  }catch{}
  if(token!==session||ticket!==req||!toolForeground){canvas.width=canvas.height=1;working=false;return}
  let found=null;try{found=DocumentScan.detect(smallImage(canvas,canvas.width,canvas.height,420))}catch{}
  // Recheck the captured photo. A stable matching live outline or a very high
  // confidence captured boundary is necessary for auto-crop; otherwise show
  // handles straight away while retaining all pixels.
  detected=found?.corners&&DocumentScan.valid(found.corners)?found.corners:null
  let stableMatch=!!detected&&wasStable>=2&&performance.now()-wasTime<3000&&closeCorners(detected,wasTrack,.075)&&wasConf>=.70
  let high=!!detected&&found.confidence>=(found.method==='edge-lines'?.90:.87)
  // A different still-photo field of view invalidates matching preview corners.
  let automatic=(stableMatch&&!photoUsed)||high
  corners=(detected||DocumentScan.full()).map(p=>({...p}));raw=canvas.getContext('2d').getImageData(0,0,canvas.width,canvas.height)
  cameraInfo=raw.width+' × '+raw.height;canvas.width=canvas.height=1
  wanted=false;working=false;halt();editing=!automatic;turned=0;filter.value='color'
  if(editing){showCorners();sync();notice('No clear page detected','Full camera image retained. Adjust corners or keep the full image.');return}
  notice('Page captured','Perspective corrected · '+cameraInfo);return render(true)
 }
 async function render(changeCrop){
  if(!raw||working)return
  working=true;let token=session,id=++epoch;sync();hint.textContent='Enhancing document…'
  await new Promise(r=>setTimeout(r,0))
  try{
   if(token!==session||id!==epoch||!raw)return
   if(changeCrop||!rectified)rectified=DocumentScan.rectify(raw,corners,4000)
   let data=DocumentScan.enhance(rectified,filter.value),tmp=document.createElement('canvas');tmp.width=data.width;tmp.height=data.height;tmp.getContext('2d').putImageData(new ImageData(data.data,data.width,data.height),0,0)
   image.width=turned%2?data.height:data.width;image.height=turned%2?data.width:data.height
   let ctx=image.getContext('2d');ctx.translate(image.width/2,image.height/2);ctx.rotate(turned*Math.PI/2);ctx.drawImage(tmp,-data.width/2,-data.height/2);tmp.width=tmp.height=1;edit.hidden=true;size()
   hint.textContent='Review '+image.width+' × '+image.height+' · change filter, crop or save.'
  }finally{if(token===session&&id===epoch){working=false;sync()}}
 }
 function showCorners(){
  image.width=raw.width;image.height=raw.height;image.getContext('2d').putImageData(raw,0,0)
  let scale=Math.min(1,1200/Math.max(raw.width,raw.height));edit.width=Math.round(raw.width*scale);edit.height=Math.round(raw.height*scale);edit.hidden=false
  hint.textContent='Drag the four handles onto page edges, or keep the full image.'
  sync();outline(edit,corners,true)
 }
 function point(e){let b=edit.getBoundingClientRect();return {x:Math.max(0,Math.min(1,(e.clientX-b.x)/b.width)),y:Math.max(0,Math.min(1,(e.clientY-b.y)/b.height))}}
 edit.onpointerdown=e=>{if(!editing||working)return;let p=point(e);drag=corners.reduce((k,c,i)=>Math.hypot(c.x-p.x,c.y-p.y)<Math.hypot(corners[k].x-p.x,corners[k].y-p.y)?i:k,0);edit.setPointerCapture(e.pointerId);e.preventDefault()}
 edit.onpointermove=e=>{if(drag<0||!editing)return;let p=point(e),q=corners.map((c,i)=>i===drag?p:c);if(DocumentScan.valid(q)){corners=q;outline(edit,corners,true)}}
 edit.onpointerup=edit.onpointercancel=()=>{drag=-1}
 filter.onchange=()=>render(false)
 cleanup.push(()=>{wanted=false;epoch++;working=false;halt();observer.disconnect();window.visualViewport?.removeEventListener('resize',size);window.removeEventListener('resize',size);app.style.removeProperty('--scannerH');raw=rectified=corners=detected=null;small.width=small.height=image.width=image.height=edit.width=edit.height=1})
 onLive(()=>{halt();working=false;if(wanted)hint.textContent='Camera paused. Return to resume.'},begin);sync();startOnEntry(begin)
}
