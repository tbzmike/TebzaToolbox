// Local non-destructive photo adjustments. Full-resolution export within the
// renderer memory and Android document-picker limits; preview is downsampled.
function photoEditor(){
 html('<p>Open a photo. Edits never overwrite your original.</p><input id="image" type="file" accept="image/*"><canvas id="photoPreview" width="320" height="240"></canvas><div class="row" id="photoTransforms"></div><label>Crop area <select id="photoRatio"><option value="free">Free crop</option><option value="1">Square 1:1</option><option value="1.333333333">4:3</option><option value="1.777777778">16:9</option><option value=".75">3:4 portrait</option></select></label><div class="row" id="photoCrop"></div><details open><summary>Adjustments</summary><label>Brightness <input id="bright" type="range" min=".2" max="2" step=".05" value="1"></label><label>Contrast <input id="photoContrast" type="range" min=".3" max="2.5" step=".05" value="1"></label><label>Saturation <input id="photoSaturation" type="range" min="0" max="2.5" step=".05" value="1"></label></details><label>Export format<select id="photoFormat"><option value="image/jpeg">JPEG</option><option value="image/png">PNG</option></select></label><label>Maximum output edge<select id="photoSize"><option value="4000">Original (up to 4000 px)</option><option value="2048">2048 px</option><option value="1280">1280 px</option></select></label>')
 let src=null,preview=$('photoPreview'),crop={x:0,y:0,w:1,h:1},rotation=0,flip=false,selecting=false,drag=null,busy=false,loadTicket=0,raf=0
 const clamp=(v,min,max)=>Math.max(min,Math.min(max,v)), origin=()=>({x:0,y:0,w:1,h:1})
 const add=(location,title,fn)=>{let b=button(title,fn);$(location).append(b);return b}
 const rotate=add('photoTransforms','Rotate 90°',()=>{rotation=(rotation+1)%4;draw()})
 const mirror=add('photoTransforms','Flip',()=>{flip=!flip;draw()})
 const reset=add('photoTransforms','Reset',()=>{crop=origin();rotation=0;flip=false;selecting=false;for(let id of ['bright','photoContrast','photoSaturation'])$(id).value=1;draw()})
 const choose=add('photoCrop','Select crop',()=>{if(!src)return;selecting=!selecting;draw()})
 const uncrop=add('photoCrop','Clear crop',()=>{crop=origin();selecting=false;draw()})
 function render(canvas,max,selection=false){
  let q=selection?origin():crop,w=Math.max(1,Math.round(src.width*q.w)),h=Math.max(1,Math.round(src.height*q.h)),ratio=Math.min(1,max/Math.max(w,h),Math.sqrt(12000000/(w*h))),ow=Math.max(1,Math.round(w*ratio)),oh=Math.max(1,Math.round(h*ratio)),turn=selection?0:rotation
  canvas.width=turn%2?oh:ow;canvas.height=turn%2?ow:oh
  let g=canvas.getContext('2d');g.save();g.translate(canvas.width/2,canvas.height/2);g.rotate(turn*Math.PI/2);if(!selection&&flip)g.scale(-1,1)
  g.filter='brightness('+Number($('bright').value)+') contrast('+Number($('photoContrast').value)+') saturate('+Number($('photoSaturation').value)+')'
  g.drawImage(src,q.x*src.width,q.y*src.height,w,h,-ow/2,-oh/2,ow,oh);g.restore()
  if(selection){let x=crop.x*canvas.width,y=crop.y*canvas.height,cw=crop.w*canvas.width,ch=crop.h*canvas.height;g.fillStyle='#0007';g.fillRect(0,0,canvas.width,y);g.fillRect(0,y,x,ch);g.fillRect(x+cw,y,canvas.width-x-cw,ch);g.fillRect(0,y+ch,canvas.width,canvas.height-y-ch);g.strokeStyle='#30efc5';g.lineWidth=3;g.strokeRect(x,y,cw,ch)}
 }
 function draw(){choose.textContent=selecting?'Apply crop':'Select crop';if(!src)return;render(preview,1000,selecting);notice(selecting?'Drag around the area to keep':Math.round(src.width*crop.w)+' × '+Math.round(src.height*crop.h),'Preview only; save a new edited copy.')}
 function point(e){let r=preview.getBoundingClientRect();return {x:clamp((e.clientX-r.left)/r.width,0,1),y:clamp((e.clientY-r.top)/r.height,0,1)}}
 preview.style.touchAction='none'
 preview.onpointerdown=e=>{if(!selecting||!src||busy)return;drag=point(e);preview.setPointerCapture(e.pointerId)}
 preview.onpointermove=e=>{if(!drag||!selecting)return;let p=point(e),dx=p.x-drag.x,dy=p.y-drag.y,w=Math.abs(dx),h=Math.abs(dy),r=Number($('photoRatio').value)
  if(r>0){let frac=r*src.height/src.width;if(w/h>frac)w=h*frac;else h=w/frac}if(w<.01||h<.01)return
  crop={x:dx<0?drag.x-w:drag.x,y:dy<0?drag.y-h:drag.y,w,h};if(!raf)raf=requestAnimationFrame(()=>{raf=0;draw()})}
 preview.onpointerup=preview.onpointercancel=()=>drag=null
 for(let id of ['bright','photoContrast','photoSaturation'])$(id).oninput=()=>{if(!raf)raf=requestAnimationFrame(()=>{raf=0;draw()})}
 $('image').onchange=async e=>{let f=e.target.files[0];if(!f)return;let token=session,ticket=++loadTicket,bitmap;try{if(f.size>25000000)throw Error('Choose an image below 25 MB');bitmap=await createImageBitmap(f);if(token!==session||ticket!==loadTicket)return
  let scale=Math.min(1,4000/Math.max(bitmap.width,bitmap.height),Math.sqrt(12000000/(bitmap.width*bitmap.height)));let c=document.createElement('canvas');c.width=Math.max(1,Math.round(bitmap.width*scale));c.height=Math.max(1,Math.round(bitmap.height*scale));c.getContext('2d').drawImage(bitmap,0,0,c.width,c.height)
  if(src)src.width=src.height=1;src=c;reset.click()
 }catch(err){if(token===session)notice('Could not open photo',err.message)}finally{bitmap?.close()}}
 button('Save image',async()=>{if(!src||busy||selecting)throw Error('Load a photo and apply the crop first');busy=true;let token=session,c=document.createElement('canvas'),mime=$('photoFormat').value;try{render(c,Number($('photoSize').value));let b=await new Promise(resolve=>c.toBlob(resolve,mime,.95));if(!b)throw Error('Could not encode photo');if(token===session&&toolForeground)writeFile('edited.'+(mime==='image/png'?'png':'jpg'),mime,b)}finally{c.width=c.height=1;busy=false}})
 cleanup.push(()=>{loadTicket++;cancelAnimationFrame(raf);if(src)src.width=src.height=1;preview.width=preview.height=1;src=null})
 notice('Choose a photo')
}
