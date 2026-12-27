
async function media(spec){
 let token=session,s=await navigator.mediaDevices.getUserMedia(spec)
 let close=()=>s.getTracks().forEach(t=>t.stop())
 if(token!==session){close();throw Error('Cancelled')}
 cleanup.push(close);return s
}
function cameraTool(id){
 if(id==='qr_generator'){
 html('<textarea id="qrtext" placeholder="Text or URL"></textarea><div id="qr"></div>')
 button('Create QR',async()=>{if(!window.qrcode)await loadLib('qrcode');qrcode.stringToBytes=qrcode.stringToBytesFuncs['UTF-8'];let qr=qrcode(0,'M');qr.addData($('qrtext').value);qr.make();$('qr').innerHTML=qr.createImgTag(6,24);notice('QR ready')})
 button('Save GIF',()=>{let img=$('qr').querySelector('img');if(img)N.exportFile('qr.gif','image/gif',img.src.split(',')[1])});return}
 let photo=id==='photo_editor',motion=id==='motion_capture',stop=id==='stop_motion',scan=id==='qr_scanner',ascii=id==='ascii_camera',mirror=id==='mirror',night=id==='night_camera'
 html('<video hidden muted autoplay playsinline></video><canvas width="640" height="480"></canvas><pre id="ascii"></pre><label>Zoom<input type="range" id="zoom" min="1" max="6" value="'+(id==='magnifier'?2:1)+'" step=".1"></label><label>Brightness<input type="range" id="bright" min=".5" max="4" value="'+(night?2.5:1)+'" step=".1"></label>')
 let v=document.querySelector('video'),c=document.querySelector('canvas'),ctx=c.getContext('2d',{willReadFrequently:true}),run=false,src=v,frames=[],previous,gray=id==='camera_scanner',angle=0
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
 if(scan){let r=jsQR(data,c.width,c.height);if(r){notice(r.data);run=false}}
 else{
 let values=[],text=''
 for(let y=0;y<c.height;y+=Math.ceil(c.height/25)){for(let x=0;x<c.width;x+=Math.ceil(c.width/42)){
 let offset=4*(y*c.width+x),l=(data[offset]+data[offset+1]+data[offset+2])/3;values.push(l);text+='@%#*+=-:. '[Math.floor(l/25.6)]}text+='\n'}
 if(ascii){$('ascii').textContent=text;notice(text)}
 if(motion&&previous&&values.reduce((a,x,i)=>a+Math.abs(x-previous[i]),0)/values.length>12){run=false;notice('Movement captured','Save this frame or resume.')}
 previous=values
 }}
 }
 if(photo){$('body').insertAdjacentHTML('beforeend','<input type="file" id="image" accept="image/*">');$('image').onchange=()=>{src=new Image();src.onload=draw;src.src=URL.createObjectURL($('image').files[0]);let u=src.src;cleanup.push(()=>URL.revokeObjectURL(u))}
 button('Rotate',()=>{angle+=90;draw()});button('Mono',()=>{gray=!gray;draw()})
 }else{
 button('Start camera',async b=>{
 if(scan&&!window.jsQR)await loadLib('jsQR')
 if(!v.srcObject){v.srcObject=await media({video:{facingMode:mirror?'user':'environment',width:{ideal:1280}}});await v.play();if(!live.drawing){live.drawing=true;later(()=>{if(run)draw()},scan?360:motion?200:90)}}
 run=true;notice(scan?'Point at a QR code':night?'Brightness enhanced':'Camera active')
 })
 button('Freeze',()=>{run=false;notice('Frame held')})
 button('Stop',()=>{run=false;if(v.srcObject)v.srcObject.getTracks().forEach(t=>t.stop());v.srcObject=null;notice('Stopped')})
 }
 $('zoom').oninput=$('bright').oninput=draw
 if(stop){
 button('Add frame',()=>{if(frames.length<100)frames.push(c.toDataURL('image/jpeg',.7));notice(frames.length+' frames')})
 button('Play',()=>{run=false;let i=0;let job=setInterval(()=>{if(i>=frames.length){clearInterval(job);return}let x=new Image();x.onload=()=>ctx.drawImage(x,0,0);x.src=frames[i++]},180);cleanup.push(()=>clearInterval(job))})
 }
 if(id==='text_scanner')button('Read English text',async()=>{run=false;await ocr(c)})
 if(id==='camera_scanner')button('Save PDF',async()=>{if(!window.PDFLib)await loadLib('pdf-lib.min');let pdf=await PDFLib.PDFDocument.create(),img=await pdf.embedJpg(c.toDataURL('image/jpeg'));pdf.addPage([c.width,c.height]).drawImage(img,{x:0,y:0,width:c.width,height:c.height});writeFile('scan.pdf','application/pdf',new Blob([await pdf.save()]))})
 button('Save image',()=>c.toBlob(b=>writeFile('picture.jpg','image/jpeg',b),'image/jpeg',.93))
}


async function ocr(canvas){
 let token=session
 notice('Reading English text…')
 if(!window.Tesseract)await loadLib('tesseract.min')
 let path=new URL('vendor/',location.href).href
 let worker=await Tesseract.createWorker('eng',1,{workerPath:path+'worker.min.js',workerBlobURL:false,corePath:path+'tesseract-core-lstm.wasm.js',langPath:path.slice(0,-1),cacheMethod:'none'})
 try{let result=await worker.recognize(canvas);if(token===session)notice(result.data.text.trim()||'No text detected')}finally{worker.terminate()}
}

