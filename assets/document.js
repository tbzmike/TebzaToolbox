// Offline document geometry. All points are normalized, clockwise from upper-left.
// The live pass examines only a tiny image; the full-resolution pass runs on Capture.
const DocumentScan=(()=>{
 const clamp=(v,a=0,b=1)=>Math.max(a,Math.min(b,v)),dist=(a,b)=>Math.hypot(a.x-b.x,a.y-b.y),cross=(a,b,c)=>(b.x-a.x)*(c.y-a.y)-(b.y-a.y)*(c.x-a.x),area=p=>Math.abs(p.reduce((s,a,i)=>s+a.x*p[(i+1)%p.length].y-a.y*p[(i+1)%p.length].x,0))/2,full=()=>[{x:0,y:0},{x:1,y:0},{x:1,y:1},{x:0,y:1}]
 function hull(pts){
  pts.sort((a,b)=>a.x-b.x||a.y-b.y);let a=[],b=[]
  for(let p of pts){while(a.length>1&&cross(a[a.length-2],a[a.length-1],p)<=0)a.pop();a.push(p)}
  for(let i=pts.length-1;i>=0;i--){let p=pts[i];while(b.length>1&&cross(b[b.length-2],b[b.length-1],p)<=0)b.pop();b.push(p)}
  return a.slice(0,-1).concat(b.slice(0,-1))
 }
 function order(q){let k=0;for(let i=1;i<q.length;i++)if(q[i].x+q[i].y<q[k].x+q[k].y)k=i;return q.slice(k).concat(q.slice(0,k))}
 function valid(q){return q?.length===4&&q.every((p,i)=>Number.isFinite(p.x)&&Number.isFinite(p.y)&&p.x>=0&&p.x<=1&&p.y>=0&&p.y<=1&&cross(q[i],q[(i+1)%4],q[(i+2)%4])>.001&&dist(p,q[(i+1)%4])>.045)&&area(q)>.035}
 function detect(image){
  const {width:w,height:h,data:d}=image,n=w*h;if(w<20||h<20)return null
  const raw=new Uint8Array(n),g=new Uint8Array(n),hist=new Int32Array(256)
  for(let i=0;i<n;i++)raw[i]=(d[4*i]*54+d[4*i+1]*183+d[4*i+2]*19)>>8
  // A small blur makes printed text and camera noise less likely to sever the paper region.
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){let i=y*w+x;let v=(raw[i]*4+raw[y*w+Math.max(x-1,0)]+raw[y*w+Math.min(x+1,w-1)]+raw[Math.max(y-1,0)*w+x]+raw[Math.min(y+1,h-1)*w+x])>>3;g[i]=v;hist[v]++}
  let sum=0;for(let i=0;i<256;i++)sum+=i*hist[i]
  let a=0,s=0,best=-1,otsu=128
  for(let i=0;i<256;i++){a+=hist[i];s+=hist[i]*i;if(!a||a===n)continue;let v=a*(n-a)*(s/a-(sum-s)/(n-a))**2;if(v>best){best=v;otsu=i}}
  function quant(p){let c=0;for(let i=0;i<256;i++){c+=hist[i];if(c>=n*p)return i}return 255}
  const lo=quant(.08),hi=quant(.92);if(hi-lo<15)return null
  const thresholds=[otsu,otsu-18,otsu+18,(lo+hi)/2,lo+(hi-lo)*.28,lo+(hi-lo)*.68].map(x=>Math.round(clamp(x,10,245))).filter((v,i,a)=>a.findIndex(x=>Math.abs(x-v)<8)===i)
  const visited=new Uint8Array(n),queue=new Int32Array(n);let found=null,score=0
  const sample=(x,y)=>g[Math.round(clamp(y,0,h-1))*w+Math.round(clamp(x,0,w-1))]
  for(let t of thresholds)for(let sign of [1,-1]){
   visited.fill(0);const matches=i=>sign*(g[i]-t)>0
   for(let i=0;i<n;i++){
    if(visited[i]||!matches(i)){visited[i]=1;continue}
    let tail=1,head=0,touch=0,minX=w,maxX=0,minY=h,maxY=0;queue[0]=i;visited[i]=1
    // Row extrema yield the same convex hull as all pixels, without sorting tens of thousands.
    while(head<tail){let j=queue[head++],x=j%w,y=(j/w)|0
     if(x===0||y===0||x===w-1||y===h-1)touch++
     minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y)
     if(x&& !visited[j-1]){visited[j-1]=1;if(matches(j-1))queue[tail++]=j-1}
     if(x<w-1&&!visited[j+1]){visited[j+1]=1;if(matches(j+1))queue[tail++]=j+1}
     if(y&&!visited[j-w]){visited[j-w]=1;if(matches(j-w))queue[tail++]=j-w}
     if(y<h-1&&!visited[j+w]){visited[j+w]=1;if(matches(j+w))queue[tail++]=j+w}
    }
    if(tail<n*.11||tail>n*.86||touch>Math.min(w,h)*.19||maxX-minX<w*.23||maxY-minY<h*.23)continue
    let left=new Int16Array(h).fill(w),right=new Int16Array(h).fill(-1);for(let k=0;k<tail;k++){let j=queue[k],x=j%w,y=(j/w)|0;if(x<left[y])left[y]=x;if(x>right[y])right[y]=x}
    let p=[];for(let y=minY;y<=maxY;y++)if(right[y]>=0){p.push({x:left[y],y});if(right[y]!==left[y])p.push({x:right[y],y})}
    let poly=hull(p);if(poly.length<4)continue
    const hullArea=area(poly);if(hullArea<n*.14||hullArea>n*.94||tail/hullArea<.58)continue
    // Reduce the convex rim to a quadrilateral, retaining the largest corner turns.
    while(poly.length>4){let k=0,m=Infinity;for(let j=0;j<poly.length;j++){let a=poly[(j+poly.length-1)%poly.length],b=poly[j],c=poly[(j+1)%poly.length],v=Math.abs(cross(a,b,c));if(v<m){m=v;k=j}}poly.splice(k,1)}
    let qa=area(poly);if(qa/hullArea<.81)continue
    let q=order(poly.map(p=>({x:p.x/(w-1),y:p.y/(h-1)})));if(!valid(q))continue
    // Check perimeter contrast on both sides of all four edges; reject internal lines,
    // busy non-documents and partial pages instead of silently cropping them.
    let total=0,min=1
    for(let k=0;k<4;k++){let u=poly[k],v=poly[(k+1)%4],dx=v.x-u.x,dy=v.y-u.y,len=Math.hypot(dx,dy),nx=-dy/len,ny=dx/len,ok=0
     for(let m=1;m<=12;m++){let f=m/13,x=u.x+dx*f,y=u.y+dy*f,contrast=sign*(sample(x+nx*3,y+ny*3)-sample(x-nx*3,y-ny*3));if(contrast>9)ok+=1}
     min=Math.min(min,ok/12);total+=ok/12
    }
    let support=total/4;if(support<.50||min<.22)continue
    let quality=support*.57+Math.min(1,qa/n/.70)*.24+qa/hullArea*.12+Math.min(1,tail/hullArea)*.07
    if(quality>score){score=quality;found={corners:q,confidence:quality}}
   }
  }
  return found
 }
 function rectify(src,q,maxSide=2200){
  if(!valid(q))throw Error('Keep the four corners in order around the page.')
  let sw=src.width,sh=src.height,p=q.map(p=>({x:p.x*(sw-1),y:p.y*(sh-1)}))
  let wd=Math.max(dist(p[0],p[1]),dist(p[3],p[2])),ht=Math.max(dist(p[0],p[3]),dist(p[1],p[2])),scale=Math.min(1,maxSide/Math.max(wd,ht)),w=Math.max(2,Math.round(wd*scale)),h=Math.max(2,Math.round(ht*scale))
  let [a,b,c,d]=p,dx1=b.x-c.x,dx2=d.x-c.x,dx3=a.x-b.x+c.x-d.x,dy1=b.y-c.y,dy2=d.y-c.y,dy3=a.y-b.y+c.y-d.y,den=dx1*dy2-dx2*dy1
  let g=0,k=0;if(Math.abs(den)>1e-8){g=(dx3*dy2-dx2*dy3)/den;k=(dx1*dy3-dx3*dy1)/den}
  let A=b.x-a.x+g*b.x,B=d.x-a.x+k*d.x,D=b.y-a.y+g*b.y,E=d.y-a.y+k*d.y
  let out=new Uint8ClampedArray(w*h*4),pixels=src.data
  for(let y=0,i=0;y<h;y++){let v=y/(h-1);for(let x=0;x<w;x++,i+=4){let u=x/(w-1),z=g*u+k*v+1,sx=clamp((A*u+B*v+a.x)/z,0,sw-1),sy=clamp((D*u+E*v+a.y)/z,0,sh-1),ix=Math.floor(sx),iy=Math.floor(sy),fx=sx-ix,fy=sy-iy,ix2=Math.min(ix+1,sw-1),iy2=Math.min(iy+1,sh-1),j=(iy*sw+ix)*4,j2=(iy*sw+ix2)*4,j3=(iy2*sw+ix)*4,j4=(iy2*sw+ix2)*4
   for(let ch=0;ch<3;ch++)out[i+ch]=(pixels[j+ch]*(1-fx)+pixels[j2+ch]*fx)*(1-fy)+(pixels[j3+ch]*(1-fx)+pixels[j4+ch]*fx)*fy
   out[i+3]=255
  }}
  return {width:w,height:h,data:out}
 }
 function enhance(src,mode='color'){
  const {width:w,height:h,data}=src;if(mode==='original')return src
  // Smooth tile-local white reference for uneven lighting. Default keeps saturated
  // graphics intact; no thresholding or destructive desaturation in colour mode.
  let nx=8,ny=8,refs=new Float32Array(nx*ny),luma=new Uint8Array(w*h)
  for(let i=0;i<luma.length;i++)luma[i]=(data[i*4]*54+data[i*4+1]*183+data[i*4+2]*19)>>8
  for(let j=0;j<ny;j++)for(let k=0;k<nx;k++){
   let hist=new Uint32Array(256),n=0
   for(let y=Math.floor(j*h/ny);y<Math.floor((j+1)*h/ny);y+=2)for(let x=Math.floor(k*w/nx);x<Math.floor((k+1)*w/nx);x+=2){hist[luma[y*w+x]]++;n++}
   let s=0,t=255;for(let i=255;i>=0;i--){s+=hist[i];if(s>=n*.19){t=i;break}}
   refs[j*nx+k]=Math.max(118,t)
  }
  // Smooth local estimates to avoid a logo generating its own artificial background.
  let smooth=refs.slice()
  for(let y=0;y<ny;y++)for(let x=0;x<nx;x++){let a=0,n=0;for(let j=-1;j<=1;j++)for(let k=-1;k<=1;k++){a+=refs[clamp(y+j,0,ny-1)*nx+clamp(x+k,0,nx-1)];n++}smooth[y*nx+x]=a/n}
  let result=new Uint8ClampedArray(data.length)
  for(let y=0;y<h;y++){let gy=clamp(y/h*ny-.5,0,ny-1),iy=gy|0,fy=gy-iy,j=Math.min(iy+1,ny-1)
   for(let x=0;x<w;x++){let gx=clamp(x/w*nx-.5,0,nx-1),ix=gx|0,fx=gx-ix,k=Math.min(ix+1,nx-1),p=y*w+x,i=p*4,bg=(smooth[iy*nx+ix]*(1-fx)+smooth[iy*nx+k]*fx)*(1-fy)+(smooth[j*nx+ix]*(1-fx)+smooth[j*nx+k]*fx)*fy
    let l=luma[p],near=(luma[y*w+Math.max(0,x-1)]+luma[y*w+Math.min(w-1,x+1)]+luma[Math.max(y-1,0)*w+x]+luma[Math.min(h-1,y+1)*w+x])/4
    let r=data[i],g=data[i+1],b=data[i+2],saturation=Math.max(r,g,b)-Math.min(r,g,b),gain=clamp(246/bg,1,1.7)
    let target=clamp((l*gain-128)*1.14+128+(l-near)*.32,0,255)
    if(mode==='bw'){target=target<166?0:255;result[i]=result[i+1]=result[i+2]=target}
    else if(mode==='gray')result[i]=result[i+1]=result[i+2]=target
    else {let weight=1-Math.min(.72,saturation/180),delta=(target-l)*weight;result[i]=r+delta;result[i+1]=g+delta;result[i+2]=b+delta}
    result[i+3]=255
   }
  }
  return {width:w,height:h,data:result}
 }
 return {detect,rectify,enhance,valid,full,area}
})()
if(typeof module!=='undefined')module.exports=DocumentScan

function documentTool(){
 html('<div class="docPreview" id="docPreview"><video id="docVideo" muted autoplay playsinline></video><canvas id="docOverlay" aria-hidden="true"></canvas></div><div id="docResult" hidden><div class="docPreview" id="docEdit"><canvas id="docImage"></canvas><canvas id="docCorners" hidden></canvas></div><label>Document filter<select id="docFilter"><option value="color">Enhanced colour</option><option value="original">Original colour (straightened)</option><option value="gray">Enhanced grayscale</option><option value="bw">Black and white</option></select></label></div><p id="docHint" role="status">Position the entire page inside the camera.</p><div class="row" id="docActions"></div>')
 const v=$('docVideo'),preview=$('docPreview'),overlay=$('docOverlay'),result=$('docResult'),image=$('docImage'),edit=$('docCorners'),filter=$('docFilter'),hint=$('docHint'),actions=$('docActions')
 let wanted=true,opening=false,req=0,timer=null,track=null,miss=0,raw=null,rectified=null,corners=null,detected=null,editing=false,drag=-1,working=false,epoch=0,turned=0
 const small=document.createElement('canvas'),smallCtx=small.getContext('2d',{willReadFrequently:true})
 function add(id,title,fn){let b=button(title,fn);b.id=id;actions.append(b);return b}
 const start=add('cameraStart','Start camera',()=>{wanted=true;return begin()}),capture=add('docCapture','Capture document',take),stop=add('docStop','Stop camera',()=>{wanted=false;halt();hint.textContent='Camera stopped. Tap Start camera to resume.'}),retry=add('docRetake','Retake',()=>{raw=rectified=corners=detected=null;turned=0;editing=false;image.width=image.height=edit.width=edit.height=1;wanted=true;sync();return begin()}),adjust=add('docAdjust','Adjust corners',()=>{editing=true;showCorners();sync()}),apply=add('docApply','Apply crop',()=>{if(!DocumentScan.valid(corners))throw Error('Move the handles around the four corners of the page.');editing=false;turned=0;return render(true)}),reset=add('docReset','Full page',()=>{corners=DocumentScan.full();showCorners()}),auto=add('docAuto','Reset detected edges',()=>{corners=(detected||DocumentScan.full()).map(p=>({...p}));showCorners()}),rotate=add('docRotate','Rotate 90°',()=>{turned=(turned+1)%4;return render(false)}),save=add('docSave','Save image',()=>{if(!working&&!editing&&raw)image.toBlob(b=>{if(b&&raw&&toolForeground)writeFile('picture.jpg','image/jpeg',b)},'image/jpeg',.95)}),pdf=add('docPdf','Save PDF',async()=>{if(working||editing||!raw)return;const token=session,jpg=image.toDataURL('image/jpeg',.94),w=image.width,h=image.height;if(!window.PDFLib)await loadLib('pdf-lib.min');if(token!==session||!toolForeground)return;let doc=await PDFLib.PDFDocument.create(),img=await doc.embedJpg(jpg);doc.addPage([w*.75,h*.75]).drawImage(img,{x:0,y:0,width:w*.75,height:h*.75});let bytes=await doc.save();if(token===session&&toolForeground)writeFile('scan.pdf','application/pdf',new Blob([bytes],{type:'application/pdf'}))})
 function sync(){
  let reviewing=!!raw;preview.hidden=reviewing;result.hidden=!reviewing;start.hidden=reviewing||opening||!!v.srcObject;capture.hidden=reviewing;capture.disabled=!v.videoWidth||!v.srcObject||working;stop.hidden=reviewing||(!v.srcObject&&!opening);retry.hidden=!reviewing;retry.disabled=working
  adjust.hidden=!reviewing||editing;apply.hidden=!reviewing||!editing;reset.hidden=auto.hidden=!reviewing||!editing;rotate.hidden=save.hidden=pdf.hidden=!reviewing||editing
  filter.parentElement.hidden=editing||!reviewing;filter.disabled=working;adjust.disabled=rotate.disabled=save.disabled=pdf.disabled=working
 }
 function halt(){
  req++;opening=false;clearInterval(timer);timer=null
  if(v.srcObject){v.srcObject.getTracks().forEach(t=>t.stop());v.srcObject=null}
  track=null;miss=0;overlay.width=overlay.height=1;sync()
 }
 function smallImage(source,w,h,size){let s=Math.min(1,size/Math.max(w,h));small.width=Math.max(20,Math.round(w*s));small.height=Math.max(20,Math.round(h*s));smallCtx.drawImage(source,0,0,small.width,small.height);return smallCtx.getImageData(0,0,small.width,small.height)}
 function outline(canvas,q,handles=false){
  let ctx=canvas.getContext('2d'),w=canvas.width,h=canvas.height;ctx.clearRect(0,0,w,h);if(!q)return
  ctx.strokeStyle='#22e8b7';ctx.fillStyle='#22e8b721';ctx.lineJoin='round';ctx.lineWidth=Math.max(2,w/115);ctx.beginPath();q.forEach((p,i)=>i?ctx.lineTo(p.x*w,p.y*h):ctx.moveTo(p.x*w,p.y*h));ctx.closePath();ctx.fill();ctx.stroke()
  if(handles)q.forEach(p=>{ctx.beginPath();ctx.fillStyle='#22e8b7';ctx.strokeStyle='#113a38';ctx.arc(p.x*w,p.y*h,Math.max(10,w/38),0,Math.PI*2);ctx.fill();ctx.stroke()})
 }
 function tick(){
  if(!v.srcObject||!v.videoWidth||!toolForeground||raw)return
  const w=v.videoWidth,h=v.videoHeight
  if(overlay.width!==w||overlay.height!==h){overlay.width=w;overlay.height=h;preview.style.aspectRatio=w+'/'+h}
  let hit=DocumentScan.detect(smallImage(v,w,h,208))
  if(hit){let q=hit.corners;track=track&&track.every((p,i)=>Math.hypot(p.x-q[i].x,p.y-q[i].y)<.13)?track.map((p,i)=>({x:p.x*.36+q[i].x*.64,y:p.y*.36+q[i].y*.64})):q;miss=0}
  else if(++miss>=2)track=null
  outline(overlay,track)
  hint.textContent=track?'Page edges found. Hold still and tap Capture document.':'Find the full page against a contrasting background. You can still capture and set corners manually.'
  capture.disabled=false
 }
 async function begin(){
  if(!wanted||!toolForeground||opening||raw||v.srcObject)return
  let token=++req,tool=session;opening=true;sync();hint.textContent='Opening camera…'
  try{let stream=await media({video:{facingMode:'environment',width:{ideal:1920},height:{ideal:1440}}},true)
   if(token!==req||tool!==session||!toolForeground||!wanted||raw){stream.getTracks().forEach(t=>t.stop());return}
   v.srcObject=stream;await v.play();if(token!==req||tool!==session||!toolForeground)return
   for(let t of stream.getTracks())t.addEventListener('ended',()=>{if(v.srcObject===stream){wanted=false;halt();hint.textContent='Camera stopped. Tap Start camera to retry.'}})
   opening=false;sync();timer=setInterval(tick,260);tick();notice('Camera active','Live document edges · offline')
  }catch(e){if(token!==req||tool!==session)return;wanted=false;halt();notice(e.name==='NotAllowedError'?'Camera access denied':'Camera unavailable','Tap Start camera to retry.');hint.textContent='Camera access is required for a live scan.'}
 }
 async function take(){
  if(working||!v.srcObject||!v.videoWidth||!toolForeground)return
  let canvas=document.createElement('canvas'),w=v.videoWidth,h=v.videoHeight,s=Math.min(1,2200/Math.max(w,h));canvas.width=Math.round(w*s);canvas.height=Math.round(h*s)
  canvas.getContext('2d',{willReadFrequently:true}).drawImage(v,0,0,canvas.width,canvas.height)
  let found=DocumentScan.detect(smallImage(canvas,canvas.width,canvas.height,360));detected=found?.corners||null;corners=(detected||DocumentScan.full()).map(p=>({...p}));raw=canvas.getContext('2d').getImageData(0,0,canvas.width,canvas.height)
  wanted=false;halt();editing=false;turned=0;filter.value='color';notice(detected?'Page captured':'No clear page detected',detected?'Perspective corrected. Review or adjust the corners.':'Whole image kept. Adjust corners to crop if needed.');return render(true)
 }
 async function render(changeCrop){
  if(!raw||working)return
  working=true;let token=session,id=++epoch;sync();hint.textContent='Preparing document…'
  // Yield once so the controls visibly respond before the bounded one-shot work.
  await new Promise(r=>setTimeout(r,0))
  try{if(token!==session||id!==epoch||!raw)return
   if(changeCrop||!rectified)rectified=DocumentScan.rectify(raw,corners)
   let data=DocumentScan.enhance(rectified,filter.value),tmp=document.createElement('canvas');tmp.width=data.width;tmp.height=data.height;tmp.getContext('2d').putImageData(new ImageData(data.data,data.width,data.height),0,0)
   image.width=turned%2?data.height:data.width;image.height=turned%2?data.width:data.height
   let ctx=image.getContext('2d');ctx.translate(image.width/2,image.height/2);ctx.rotate(turned*Math.PI/2);ctx.drawImage(tmp,-data.width/2,-data.height/2);edit.hidden=true;$('docEdit').style.aspectRatio=image.width+'/'+image.height
   hint.textContent=detected?'Check the corrected page. Choose a filter or adjust corners before saving.':'No document found automatically. Full image retained; use Adjust corners if needed.'
  }finally{if(token===session&&id===epoch){working=false;sync()}}
 }
 function showCorners(){
  image.width=raw.width;image.height=raw.height;image.getContext('2d').putImageData(raw,0,0);edit.width=raw.width;edit.height=raw.height;edit.hidden=false;$('docEdit').style.aspectRatio=raw.width+'/'+raw.height;hint.textContent='Drag the four corner handles onto the page edges, then Apply crop.';outline(edit,corners,true)
 }
 function point(e){let b=edit.getBoundingClientRect();return {x:Math.max(0,Math.min(1,(e.clientX-b.x)/b.width)),y:Math.max(0,Math.min(1,(e.clientY-b.y)/b.height))}}
 edit.onpointerdown=e=>{if(!editing)return;let p=point(e);drag=corners.reduce((k,c,i)=>Math.hypot(c.x-p.x,c.y-p.y)<Math.hypot(corners[k].x-p.x,corners[k].y-p.y)?i:k,0);edit.setPointerCapture(e.pointerId);e.preventDefault()}
 edit.onpointermove=e=>{if(drag<0||!editing)return;let p=point(e),q=corners.map((c,i)=>i===drag?p:c);if(DocumentScan.valid(q)){corners=q;outline(edit,corners,true)}}
 edit.onpointerup=edit.onpointercancel=()=>{drag=-1}
 filter.onchange=()=>render(false)
 cleanup.push(()=>{wanted=false;epoch++;halt();raw=rectified=corners=detected=null;small.width=small.height=image.width=image.height=edit.width=edit.height=1})
 onLive(()=>{halt();if(wanted)notice('Camera paused')},begin);sync();startOnEntry(begin)
}
