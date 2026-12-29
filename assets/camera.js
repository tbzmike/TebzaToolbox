
async function media(spec,owned=false){
 if(!toolForeground)throw Error('Tool is not visible');let token=session,s=await navigator.mediaDevices.getUserMedia(spec)
 let close=()=>s.getTracks().forEach(t=>t.stop())
 if(token!==session||!toolForeground){close();throw Error('Cancelled')}
 if(!owned)cleanup.push(close);return s
}
function cameraTool(id){
 if(id==='camera_scanner')return documentTool()
 if(id==='photo_editor')return photoEditor()
 if(id==='qr_generator'){
 html('<textarea id="qrtext" placeholder="Text or URL"></textarea><div id="qr"></div>')
 button('Create QR',async()=>{if(!window.qrcode)await loadLib('qrcode');qrcode.stringToBytes=qrcode.stringToBytesFuncs['UTF-8'];let qr=qrcode(0,'M');qr.addData($('qrtext').value);qr.make();$('qr').innerHTML=qr.createImgTag(6,24);notice('QR ready')})
 button('Save GIF',()=>{let img=$('qr').querySelector('img');if(img)N.exportFile('qr.gif','image/gif',img.src.split(',')[1])});return}
 let textScan=id==='text_scanner',photo=id==='photo_editor',motion=id==='motion_capture',stop=id==='stop_motion',scan=id==='qr_scanner',ascii=id==='ascii_camera',mirror=id==='mirror',night=id==='night_camera'
 html('<video hidden muted autoplay playsinline></video><canvas width="640" height="480"></canvas><pre id="ascii"></pre><label>Zoom<input type="range" id="zoom" min="1" max="6" value="'+(id==='magnifier'?2:1)+'" step=".1"></label><label>Brightness<input type="range" id="bright" min=".5" max="4" value="'+(night?2.5:1)+'" step=".1"></label>')
 let v=document.querySelector('video'),c=document.querySelector('canvas'),ctx=c.getContext('2d',{willReadFrequently:true}),run=false,src=v,frames=[],previous,gray=id==='camera_scanner',angle=0,request=0,opening=false,frameJob=null,wanted=!photo,startButton,freezeButton,stopButton,halt=()=>{}
 function draw(){
 let w=src.videoWidth||src.naturalWidth,h=src.videoHeight||src.naturalHeight;if(!w)return
 let scale=Math.min(1,1280/Math.max(w,h));let swap=angle%180!==0
 c.width=(swap?h:w)*scale;c.height=(swap?w:h)*scale
 ctx.save();ctx.translate(c.width/2,c.height/2);ctx.rotate(angle*pi/180)
 let z=+$('zoom').value*scale;ctx.scale(mirror?-z:z,z)
 ctx.filter='brightness('+$('bright').value+') '+(gray?'grayscale(1) contrast(1.6)':night?'contrast(1.25)':'')
 ctx.drawImage(src,-w/2,-h/2);ctx.restore()
 if(id==='gps_camera'&&lastGPS){ctx.fillStyle='#000a';ctx.fillRect(0,c.height-55,c.width,55);ctx.fillStyle='white';ctx.font='22px sans-serif';ctx.fillText(lastGPS.lat.toFixed(6)+', '+lastGPS.lon.toFixed(6)+' · '+new Date().toLocaleDateString(),12,c.height-19)}
 if(scan||ascii||motion){
 let data=ctx.getImageData(0,0,c.width,c.height).data
 if(scan){let r=jsQR(data,c.width,c.height);if(r){wanted=false;halt();notice(r.data)}}
 else{
 let values=[],text=''
 for(let y=0;y<c.height;y+=Math.ceil(c.height/25)){for(let x=0;x<c.width;x+=Math.ceil(c.width/42)){
 let offset=4*(y*c.width+x),l=(data[offset]+data[offset+1]+data[offset+2])/3;values.push(l);text+='@%#*+=-:. '[Math.floor(l/25.6)]}text+='\n'}
 if(ascii){$('ascii').textContent=text;notice(text)}
 if(motion&&previous&&values.reduce((a,x,i)=>a+Math.abs(x-previous[i]),0)/values.length>12){wanted=false;halt();notice('Movement captured','Save this frame or resume.')}
 previous=values
 }}
 }
 if(photo){$('body').insertAdjacentHTML('beforeend','<input type="file" id="image" accept="image/*">');$('image').onchange=()=>{src=new Image();src.onload=draw;src.src=URL.createObjectURL($('image').files[0]);let u=src.src;cleanup.push(()=>URL.revokeObjectURL(u))}
 button('Rotate',()=>{angle+=90;draw()});button('Mono',()=>{gray=!gray;draw()})
 }else{
 function cameraStatus(){startButton.hidden=!!v.srcObject||opening;freezeButton.disabled=!v.srcObject;stopButton.disabled=!v.srcObject&&!opening}
 halt=function(){
  request++;opening=false;run=false;clearInterval(frameJob);frameJob=null
  if(v.srcObject){v.srcObject.getTracks().forEach(t=>t.stop());v.srcObject=null}
  if(startButton)cameraStatus()
 }
 async function startCamera(){
  if(!wanted||!toolForeground||opening||v.srcObject)return
  let t=++request,tool=session;opening=true;cameraStatus();notice('Opening camera…')
  try{
   if(scan&&!window.jsQR)await loadLib('jsQR')
   if(t!==request||tool!==session||!toolForeground)return
   let stream=await media({video:{facingMode:mirror?'user':'environment',width:{ideal:textScan?2560:1280}}},true)
   if(t!==request||tool!==session||!toolForeground||!wanted){stream.getTracks().forEach(track=>track.stop());return}
   v.srcObject=stream;await v.play()
   if(t!==request||tool!==session||!toolForeground)return
   for(let track of stream.getTracks())track.addEventListener('ended',()=>{if(v.srcObject===stream){wanted=false;halt();notice('Camera stopped','Tap Start camera to retry.')}})
   opening=false;run=true;cameraStatus();frameJob=setInterval(()=>{if(run&&toolForeground)draw()},scan?360:motion?200:90);notice(scan?'Point at a QR code':night?'Brightness enhanced':'Camera active')
  }catch(e){if(t!==request||tool!==session)return;wanted=false;halt();notice(e.name==='NotAllowedError'?'Camera access denied':'Camera unavailable','Tap Start camera to retry.')}
 }
 startButton=button('Start camera',()=>{wanted=true;return startCamera()});startButton.id='cameraStart'
 freezeButton=button('Freeze',()=>{wanted=false;halt();notice('Frame held','Tap Start camera to resume.')})
 stopButton=button('Stop',()=>{wanted=false;halt();notice('Stopped')})
 cleanup.push(()=>{wanted=false;halt()})
 onLive(()=>{halt();if(wanted)notice('Camera paused')},startCamera)
 cameraStatus();startOnEntry(startCamera)
 }
 $('zoom').oninput=$('bright').oninput=draw
 if(stop){
 button('Add frame',()=>{if(frames.length<100)frames.push(c.toDataURL('image/jpeg',.7));notice(frames.length+' frames')})
 button('Play',()=>{wanted=false;halt();let i=0;let job=setInterval(()=>{if(i>=frames.length){clearInterval(job);return}let x=new Image();x.onload=()=>ctx.drawImage(x,0,0);x.src=frames[i++]},180);cleanup.push(()=>clearInterval(job))})
 }
 if(textScan||scan){
  const input=document.createElement('input');input.type='file';input.accept='image/*';input.hidden=true;input.id='scanImport';$('body').append(input)
  let importSeq=0,importing=false
  button('Import image',()=>{if(!importing)input.click()})
  input.onchange=async()=>{let f=input.files[0];input.value='';if(!f||importing)return;let token=session,seq=++importSeq;importing=true;wanted=false;halt();let bitmap
   try{if(f.size>25000000)throw Error('Choose an image below 25 MB');bitmap=await createImageBitmap(f);if(token!==session||seq!==importSeq||!toolForeground)return
    let scale=Math.min(1,3200/Math.max(bitmap.width,bitmap.height),Math.sqrt(8000000/(bitmap.width*bitmap.height)));c.width=Math.round(bitmap.width*scale);c.height=Math.round(bitmap.height*scale);ctx.drawImage(bitmap,0,0,c.width,c.height)
    if(scan){if(!window.jsQR)await loadLib('jsQR');if(token!==session||!toolForeground)return;let hit=jsQR(ctx.getImageData(0,0,c.width,c.height).data,c.width,c.height);notice(hit?hit.data:'No QR code detected',hit?'Imported QR · use Copy to save its contents':'Try a sharper or closer photo.')}
    else await ocr(c,true)
   }catch(e){if(token===session&&toolForeground)notice('Could not read image',e.message)}finally{bitmap?.close();if(token===session)importing=false}}
  cleanup.push(()=>importSeq++)
 }
 if(textScan)button('Read English text',async()=>{if(!v.videoWidth&&!c.width)return;let canvas=c
  if(v.srcObject&&v.videoWidth){canvas=document.createElement('canvas');let s=Math.min(1,3200/Math.max(v.videoWidth,v.videoHeight));canvas.width=Math.round(v.videoWidth*s);canvas.height=Math.round(v.videoHeight*s);canvas.getContext('2d').drawImage(v,0,0,canvas.width,canvas.height)}
  wanted=false;halt();await ocr(canvas,true);if(canvas!==c)canvas.width=canvas.height=1})
 if(id==='camera_scanner')button('Save PDF',async()=>{if(!window.PDFLib)await loadLib('pdf-lib.min');let pdf=await PDFLib.PDFDocument.create(),img=await pdf.embedJpg(c.toDataURL('image/jpeg'));pdf.addPage([c.width,c.height]).drawImage(img,{x:0,y:0,width:c.width,height:c.height});writeFile('scan.pdf','application/pdf',new Blob([await pdf.save()]))})
 button('Save image',()=>c.toBlob(b=>writeFile('picture.jpg','image/jpeg',b),'image/jpeg',.93))
}


let ocrJob=null
async function ocr(canvas,enhance=false,onResult=null,onProgress=null){
 if(ocrJob)return notice('Reading text…','Wait for the current scan to finish.')
 let token=session,job={worker:null,cancelled:false};ocrJob=job
 const cancel=()=>{job.cancelled=true;job.worker?.terminate().catch(()=>{});if(ocrJob===job)ocrJob=null}
 cleanup.push(cancel)
 onLive(cancel,()=>{})
 notice('Reading English text…','Processed locally on your phone.')
 let processed=null
 try{
  if(!window.Tesseract)await loadLib('tesseract.min')
  if(job.cancelled||token!==session||!toolForeground)return
  if(enhance&&typeof DocumentScan!=='undefined'){
   let s=Math.min(1,2600/Math.max(canvas.width,canvas.height)),c=document.createElement('canvas');c.width=Math.round(canvas.width*s);c.height=Math.round(canvas.height*s);let ctx=c.getContext('2d');ctx.drawImage(canvas,0,0,c.width,c.height);let data=DocumentScan.enhance(ctx.getImageData(0,0,c.width,c.height),'gray');ctx.putImageData(new ImageData(data.data,data.width,data.height),0,0);processed=c
  }
  let path=new URL('vendor/',location.href).href
  job.worker=await Tesseract.createWorker('eng',1,{workerPath:path+'worker.min.js',workerBlobURL:false,corePath:path+'tesseract-core-lstm.wasm.js',langPath:path.slice(0,-1),cacheMethod:'none',logger:m=>{if(!job.cancelled&&token===session&&toolForeground&&m.status==='recognizing text')(notice('Reading English text… '+Math.round(m.progress*100)+'%'),onProgress?.('Reading text… '+Math.round(m.progress*100)+'%'))}})
  if(job.cancelled||token!==session||!toolForeground)return
  let result=await job.worker.recognize(processed||canvas)
  if(!job.cancelled&&token===session&&toolForeground){let t=result.data.text.trim();notice(t||'No text detected','English OCR · verify text before relying on it.');if(t&&onResult)onResult(t);else if(!t)onProgress?.('No text detected. Try a clearer scan.')}
 }catch(e){if(!job.cancelled&&token===session&&toolForeground)(notice('Text recognition failed',e.message),onProgress?.('Text recognition failed. Try again.'))}
 finally{if(processed)processed.width=processed.height=1;if(job.worker)await job.worker.terminate().catch(()=>{});if(ocrJob===job)ocrJob=null}
}
