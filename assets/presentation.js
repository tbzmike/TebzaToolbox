
const advice={
 compass:'Lay your phone flat. The direction at the top is where you are facing.',
 spirit_level:'Place the phone flat. When the bubble is centred, the surface is level.',
 inclinometer:'Rest the phone on a surface to see how steeply it slopes.',
 pendulum:'Hold the phone upright. The line shows the direction of gravity.',
 protractor:'Align one edge and tap Reset. Rotate the phone to measure the angle.',
 magnetic_field:'Move the phone slowly. Magnets and nearby electronics can affect the reading.',
 metal_detector:'Tap Reset away from metal. Move slowly and watch for a change. Some metals have no magnetic effect.',
 step_counter:'Walk with your phone. Counting starts after the first sensor update.',
 humidity:'Shows moisture in the air. A dedicated humidity sensor is required.',
 room_temperature:'Measures the surrounding air on phones with an ambient temperature sensor.',
 air_pressure:'Measures the weight of the air above you with the phone’s barometer.',
 relative_altitude:'Tap Reset at your starting point. Weather changes can affect the height estimate.',
 light_meter:'Point the front of your phone toward the light. Keep your fingers clear of the sensor.',
 vibration_meter:'Rest the phone on the surface and compare the movement before and after.',
 proximity_sensor:'Move your hand towards the top of the screen. Some phones only report near or far.',
 rotation_speed:'Turn the phone to see how quickly it rotates.',
 linear_acceleration:'Move the phone to see changes in speed or direction.',
 g_force:'At rest, a phone on a desk should read about 1 g.',
 heart_rate:'Requires a dedicated heart rate sensor. The camera is not used.',
 gps_speedometer:'GPS starts when you open this tool. Outdoors gives the best signal.',
 path_tracker:'Start outdoors, then walk. The line traces your route with north at the top.',
 my_location:'Start GPS outdoors. The smaller the accuracy distance, the more precise the reading.',
 gps_camera:'Camera and GPS start when you open this tool. Coordinates appear once a location fix is available.',
 sound_meter:'Compare quiet and loud sounds. The meter shows microphone input, not calibrated room loudness.',
 instrument_tuner:'Play one steady note. Aim for the centre of the scale.',
 voice_recorder:'Start recording, then tap Stop to listen and save.',
 microphone:'Use headphones to avoid feedback.',
 timer:'Keep this page open.',
 camera_scanner:'Hold all four page edges in view. Capture or import, remove shadows and mild text curvature, review and export.',
 text_scanner:'Capture clear English text or import a photo. Recognition runs locally.',
 qr_scanner:'Scan a QR code with the camera or import a gallery photo.',
 motion_capture:'Prop up the phone. A sudden change holds the frame for you to review.',
 night_camera:'Adjust brightness to reveal details in dim light. The camera still needs some light.',
 stop_motion:'Move the object slightly between frames. Add each frame, then play the sequence.',
 magnifier:'The camera starts automatically. Move the zoom slider or freeze the image to read small print.',
 mirror:'Use the front camera as a mirror. Freeze to check the image.',
 photo_editor:'Choose a picture, crop, rotate, adjust and save a new copy.',
 ascii_camera:'Point at a simple shape to turn the picture into text.',
 battery_monitor:'Battery readings are updated when you open this tool.',
 network_speed:'These are current downloads and uploads across the phone, not a speed test.',
 wifi_signal:'A stronger signal is closer to zero. Link speed is between your phone and the router.',
 file_transfer:'Choose files and a transfer method. Quick Share and Bluetooth appear in Android’s share sheet when supported.',
 calculator:'Enter a calculation and tap =. Tap any previous answer to use it again.'
}
function readyTool(t){
 const area=$('body'),result=document.querySelector('#app section'),id=t.id
 app.classList.add('usingTool');app.dataset.tool=id
 
 const top=app.firstElementChild,title=app.querySelector('h1')
 top.classList.add('toolTop');top.insertBefore(title,$('save'));$('back').innerHTML=svg(colourArt['arrow-left']);$('back').setAttribute('aria-label','Back')
 $('save').setAttribute('aria-label','Favourite')
 const tip=advice[id]
 if(tip){let el=document.createElement('p');el.className='hint';el.textContent=tip;top.after(el)}
 const d=t.definition
 if(typeof d==='number'&&d>0){
  let old=area.querySelector('p');if(old&&tip)old.remove()
  let graph=area.querySelector('canvas');graph.className='instrument';graph.width=680;graph.height=440
  if($('answer').textContent.includes('Waiting'))$('answer').textContent='Looking for a reading…'
 }
 if(id==='calculator'){
  let log=document.createElement('div');log.id='calcLog';result.after(log)
  const saved=()=>{try{return JSON.parse(localStorage.sums||'[]')}catch{return []}}
  function redraw(){
   log.innerHTML='';let values=saved();if(!values.length)return
   for(let s of values){let b=document.createElement('button');b.textContent=s;b.onclick=()=>{$('val').value=s.split(' = ').pop();$('val').dispatchEvent(new Event('input'));notice('Ready')};log.append(b)}
   let clear=document.createElement('button');clear.textContent='Clear history';clear.onclick=()=>{localStorage.removeItem('sums');redraw()};log.append(clear)
  }
  redraw();area.addEventListener('calculated',e=>{localStorage.sums=JSON.stringify([e.detail,...saved().filter(s=>s!==e.detail)].slice(0,24));redraw()})
 }
 if(id==='sound_meter'||id==='instrument_tuner'||id==='voice_recorder'||id==='gps_speedometer'||id==='path_tracker'||id==='network_speed'){
  area.insertAdjacentHTML('afterbegin','<canvas class="instrument" id="viz" width="680" height="410"></canvas>')
  dial($('viz'),0,'',id==='path_tracker'?'Waiting for a route':id==='voice_recorder'?'Ready to record':'Ready',0)
 }
 if(t.category==='Text & data'){
  let job;cleanup.push(()=>clearTimeout(job))
  $('text').oninput=()=>{clearTimeout(job);job=setTimeout(()=>{if($('text').value.trim()||id==='word_count')$('run').click();else notice('Enter text')},250)}
  $('run').textContent=['shuffle_list','pick_a_line'].includes(id)?'Try again':'Update'
 }
 if(typeof d==='string'){
  let from=$('from'),to=$('to')
  for(let [el,name] of [[from,'From'],[to,'To']]){let l=document.createElement('label');l.textContent=name;el.before(l);l.append(el)}
  $('swap').setAttribute('aria-label','Swap units')
  let previous=JSON.parse(localStorage['unit.'+id]||'[0,1]')
  from.selectedIndex=previous[0];to.selectedIndex=previous[1]
  let refresh=()=>{localStorage['unit.'+id]=JSON.stringify([from.selectedIndex,to.selectedIndex]);area.oninput()}
  from.onchange=to.onchange=refresh;$('swap').addEventListener('click',refresh);refresh()
 }
 if(t.category!=='Everyday'&&(Array.isArray(d)||area.querySelector('label input[type=number]')&&id.endsWith('_estimate'))){
  let inputs=Array.from(area.querySelectorAll('input'))
  const examples={steel_sheet_mass:[6,1,2],cut_list:[6000,2900,2],concrete_volume:[5,4,100,5],tiles:[14,600,600,10],paint_quantity:[40,2,10],discount:[500,20],split_bill:[450,3,10],fuel_cost:[120,7,22],trip_time:[120,80],loan_payment:[12000,10,12],break_even:[500,25,15],reject_rate:[2,100],triangle:[3,4,5],right_triangle:[3,4],slope:[1,5],running_pace:[5,30],savings_goal:[5000,1500,500],monthly_budget:[12000,5000,3000],electricity_cost:[1000,2,30,3],energy:[1],height_estimate:[10,30,1.6],distance_estimate:[1.6,30]}
  let example=examples[id]||[10,5,3,2]
  let row=document.createElement('div');row.className='row';area.append(row)
  for(let label of ['Try an example','Clear']){let b=document.createElement('button');b.textContent=label;row.append(b);b.onclick=()=>{inputs.forEach((el,j)=>el.value=label==='Clear'?el.defaultValue:examples[id]?example[j]:el.defaultValue||example[j]);area.oninput()}}
  area.addEventListener('input',()=>{if(id==='cut_list'||id==='rectangle'||id==='right_triangle'||id==='slope')sketch(id,inputs)})
  if(['cut_list','rectangle','right_triangle','slope'].includes(id)){
   let orig=area.oninput;area.oninput=()=>{orig();sketch(id,inputs)}
  }
 }
 if(['counter','rpm_meter','stopwatch','countdown_timer'].includes(id)){
  const btns=area.querySelectorAll('button')
  if(id==='countdown_timer')area.insertBefore(result,btns[0]);else area.before(result)
  btns[0].classList.add('on')
 }
 if(id==='countdown_timer'){
  let row=document.createElement('div');row.className='row';$('secs').parentNode.after(row)
  for(let n of [30,60,180,300,600]){let b=document.createElement('button');b.textContent=n<60?n+' s':n/60+' min';b.onclick=()=>{if($('secs').disabled)return;$('secs').value=n;$('secs').dispatchEvent(new Event('input'))};row.append(b)}
  notice(clockLabel(60000))
 }
 if(id==='stopwatch')notice(clockLabel(0))
 if(['light_meter','compass','metal_detector','inclinometer','step_counter','protractor','spirit_level','sound_meter','instrument_tuner','path_tracker','gps_speedometer','battery_monitor','countdown_timer','stopwatch','voice_recorder'].includes(id))$('caption').textContent=t.name.toUpperCase()
 if((t.category==='Camera'&&id!=='camera_scanner'&&area.querySelector('canvas'))||id==='gps_camera'){
  const canvas=area.querySelector('canvas')
  let start=[...area.querySelectorAll('button')].find(b=>b.textContent==='Start camera')
  if(start){canvas.before(start);start.classList.add('on')
   let wrap=document.createElement('div');wrap.className='photoFrame';canvas.before(wrap);wrap.append(canvas)
   if(['qr_scanner','text_scanner'].includes(id))wrap.classList.add('scanFrame')
  }
 }
 let other=app.querySelector('footer');if(other){
 const more=document.createElement('details');more.innerHTML='<summary>Shortcuts & sharing</summary>';other.before(more);more.append($('link'),other)
 }
}
function clockLabel(ms){let seconds=Math.floor(ms/1000);return [Math.floor(seconds/3600),Math.floor(seconds/60)%60,seconds%60].map(n=>String(n).padStart(2,'0')).join(':')+'.'+String(Math.floor(ms%1000/10)).padStart(2,'0')}
function sketch(id,inputs){
 $('sketch')?.remove()
 let [a,b,k]=inputs.map(e=>e.valueAsNumber)
 if(!(b>0&&(id==='slope'?a!==0:a>0)))return
 let c=document.createElement('canvas');c.id='sketch';c.width=660;c.height=230;$('body').after(c)
 let g=c.getContext('2d');g.strokeStyle='#2563bb';g.fillStyle='#cce1ff';g.lineWidth=4;g.textAlign='center';g.font='bold 24px sans-serif'
 if(id==='cut_list'){
 if(!(k>=0))return
 let n=Math.floor((a+k)/(b+k)),rem=a-n*b-Math.max(n-1,0)*k
 g.fillStyle='#f6c485';g.fillRect(30,60,600,60)
 for(let i=0;i<Math.min(400,n);i++){g.fillStyle=i%2?'#145fba':'#3797de';g.fillRect(30+600*i*(b+k)/a,60,Math.max(1,600*b/a-2),60)}
 g.fillStyle='#163351';g.fillText(n+' pieces   ·   '+fmt(rem)+' mm left before end trim',330,176);return}
 let length=id==='slope'?b:a,height=id==='slope'?Math.abs(a):b,scale=Math.min(430/length,130/height),w=length*scale,h=height*scale,l=330-w/2
 g.beginPath();g.moveTo(l,168);g.lineTo(l+w,168);if(id==='slope'&&a<0)g.lineTo(l,168-h);else{g.lineTo(l+w,168-h);if(id==='rectangle')g.lineTo(l,168-h)}g.closePath();g.fill();g.stroke()
 g.fillStyle='#153257';g.fillText(length,330,204);g.fillText(id==='slope'?a:height,id==='slope'&&a<0?l-47:l+w+47,175-h/2)
}
function dial(c,f,value,caption,pct=.5){
 if(!c)return
 let g=c.getContext('2d');g.clearRect(0,0,c.width,c.height)
 let x=c.width/2,y=286,start=Math.PI*.86,end=Math.PI*2.14
 function arc(stop,colour){g.lineWidth=27;g.lineCap='round';g.strokeStyle=colour;g.beginPath();g.arc(x,y,222,start,stop);g.stroke()}
 arc(end,'#dbe6f4')
 if(f>0)arc(start+Math.min(1,f)*(end-start),pct>.85?'#da7231':'#15766e')
 g.textAlign='center';g.fillStyle='#17304e';g.font='bold 58px sans-serif';g.fillText(value,x,247,425);g.fillStyle='#315579';g.font='bold 29px sans-serif';g.fillText(caption,x,301,410)
}
function instrument(d,v,x,y,z,p,a){
 let c=document.querySelector('#body canvas');if(!c)return
 const g=c.getContext('2d'),min=Math.min(...p),max=Math.max(...p)
 const definitions={
  2:[100,'µT','Magnetic field'],5:[100000,'lux',v<10?'Very dim':v<100?'Dim':v<500?'Indoor light':v<5000?'Bright':'Very bright'],
  6:[1100,'hPa','Air pressure'],106:[100,'m',v>1?'Above start':v< -1?'Below start':'Near start'],
  4:[360,'°/s','Rotation speed'],10:[15,'m/s²','Acceleration'],8:[8,'cm',v===0?'Near sensor':'Sensor clear'],
  13:[50,'°C','Air temperature'],12:[100,'%','Relative humidity'],19:[1000,'steps','Since first reading'],
  21:[220,'bpm','Pulse'],101:[3,'g','Gravity included'],110:[5,'m/s²',v<.15?'Very little movement':'Movement detected'],
  102:[50,'µT',Math.abs(v)<3?'Little change':Math.abs(v)<15?'Field changed':'Strong change'],9:[90,'°',v<1?'Nearly flat':v>89?'Upright':'Tilt from flat']
 }
 if(definitions[d]){
  let [limit,unit,label]=definitions[d],f=Math.min(1,Math.abs(v)/limit)
  if(d===5)f=Math.log10(1+v)/5
  if(d===6)f=(v-700)/400
  if(d===19)f=v/Math.max(1000,Math.ceil(v/1000)*1000)
  dial(c,f,Number(v.toFixed(d===19?0:2))+' '+unit,label)
  g.beginPath();p.forEach((m,i)=>g.lineTo(40+i*600/89,410-(m-min)*46/Math.max(.1,max-min)));g.lineWidth=4;g.strokeStyle='#3984c6';g.stroke()
  return true
 }
 return false
}
function pathPlot(){
 let c=$('viz');if(!c||!live.path.length)return
 let g=c.getContext('2d'),p=live.path,lat=p[0][0],lon=p[0][1],cos=Math.cos(lat*Math.PI/180),xy=[],l=Infinity,r=-Infinity,t=Infinity,b=-Infinity,stride=Math.max(1,Math.floor(p.length/500))
 // Full points stay in the CSV; limit the display path to about 500 samples and retain segment breaks.
 for(let i=0;i<p.length;i++){let [a,z,segment]=p[i],u=((z-lon+540)%360-180)*cos*111195,v=(lat-a)*111195;l=Math.min(l,u);r=Math.max(r,u);t=Math.min(t,v);b=Math.max(b,v);if(i%stride===0||i===p.length-1||p[i-1]?.[2]!==segment||p[i+1]?.[2]!==segment)xy.push([u,v,segment])}
 let scale=Math.min(550/Math.max(15,r-l),286/Math.max(15,b-t))
 g.clearRect(0,0,680,410);g.fillStyle='#2f536f';g.font='bold 24px sans-serif';g.fillText('N ↑',590,48)
 g.strokeStyle='#dbe4ef';g.lineWidth=1;for(let i=0;i<680;i+=42){g.beginPath();g.moveTo(i,0);g.lineTo(i,410);g.moveTo(0,i);g.lineTo(680,i);g.stroke()}
 let coords=xy.map(([u,v,segment])=>[340+(u-(l+r)/2)*scale,205+(v-(t+b)/2)*scale,segment])
 g.beginPath();g.lineWidth=7;g.strokeStyle='#2164ce';coords.forEach(([u,v,segment],i)=>!i||coords[i-1][2]!==segment?g.moveTo(u,v):g.lineTo(u,v));g.stroke()
 for(let i of [0,coords.length-1]){g.fillStyle=i?'#14765e':'#d26030';g.beginPath();g.arc(coords[i][0],coords[i][1],12,0,Math.PI*2);g.fill()}
}


const unitNames={
 m:'Metres',km:'Kilometres',cm:'Centimetres',mm:'Millimetres','µm':'Micrometres',in:'Inches',ft:'Feet',yd:'Yards',mi:'Miles',nmi:'Nautical miles',kg:'Kilograms',g:'Grams',mg:'Milligrams',t:'Tonnes',lb:'Pounds',oz:'Ounces',stone:'Stones','°C':'Celsius','°F':'Fahrenheit',K:'Kelvin','km/h':'Kilometres per hour','m/s':'Metres per second',mph:'Miles per hour',knots:'Knots','m²':'Square metres','km²':'Square kilometres','cm²':'Square centimetres','mm²':'Square millimetres',ha:'Hectares','ft²':'Square feet',acre:'Acres',L:'Litres',mL:'Millilitres','m³':'Cubic metres','US-gal':'US gallons','UK-gal':'UK gallons','US-cup':'US cups',s:'Seconds',ms:'Milliseconds',min:'Minutes',h:'Hours',Pa:'Pascals',kPa:'Kilopascals',psi:'Pounds per square inch',atm:'Atmospheres',J:'Joules',kJ:'Kilojoules',Wh:'Watt hours',kWh:'Kilowatt hours',kcal:'Kilocalories',W:'Watts',kW:'Kilowatts',MW:'Megawatts',hp:'Horsepower',N:'Newtons',kN:'Kilonewtons','°':'Degrees',rad:'Radians',Hz:'Hertz',rpm:'Revolutions per minute',A:'Amperes',V:'Volts','Ω':'Ohms',tsp:'Teaspoons',tbsp:'Tablespoons','metric-cup':'Metric cups',B:'Bytes',MB:'Megabytes',GB:'Gigabytes',TB:'Terabytes','L/100km':'Litres per 100 km','km/L':'Kilometres per litre','mpg-US':'Miles per US gallon','mpg-UK':'Miles per UK gallon'
}
function unitCards(){
 let to=$('to'),from=$('from'),area=$('body')
 function full(s){return current.id==='acceleration'&&s==='g'?'Standard gravity':unitNames[s]||s}
 for(let e of [from,to])for(let opt of e.options){opt.value=opt.text;opt.text=full(opt.value)}
 const details=$('detail')
 function redraw(){
 if(!details.innerText.trim())return
 let lines=details.textContent.split('\n')
 details.textContent=''
 for(let line of lines){
 let [num,s]=line.split(' ');if(!s)continue
 let b=document.createElement('button');b.className='equivalent';b.textContent=full(s)
 let value=document.createElement('span');value.textContent=num+' '+s;b.append(value)
 b.onclick=()=>{to.value=s;to.onchange()};details.append(b)
 }
 }
 let old=area.oninput;area.oninput=()=>{old();redraw()};redraw()
}
function moreControls(id){
 const area=$('body'),controls=Array.from(area.querySelectorAll('button'))
 if(id==='ir_remote'){
  let code=$('code'),manual=controls.pop()
  let panel=document.createElement('div');panel.className='remoteKeys'
  const buttons=['Power','Volume +','Volume −','Mute','Channel +','Channel −']
  for(let i of [0,3,1,4,2,5]){controls[i].textContent=buttons[i];panel.append(controls[i])}
  area.append(panel)
  const details=document.createElement('details');details.innerHTML='<summary>Send a custom infrared code</summary>';details.append(code,manual);area.append(details)
 }
 if(['instrument_tuner','voice_recorder','sound_meter','microphone'].includes(id)&&controls[0])controls[0].classList.add('on')
 if(id==='metronome'||id==='tone_generator'){
 let met=id==='metronome'
 let row=document.createElement('div');row.className='row'
 for(let f of (met?[60,90,120]:[220,440,880])){let btn=document.createElement('button');btn.textContent=f+(met?' BPM':' Hz');btn.onclick=()=>{$('hz').value=f};row.append(btn)}
 area.insertBefore(row,controls[0])
 }
 if(id==='wifi_signal'||id==='mobile_signal'){
 let bars=document.createElement('div');bars.className='signalBars'
 for(let i=0;i<4;i++){let el=document.createElement('span');el.style.height=(20+20*i)+'%';bars.append(el)}
 area.prepend(bars)
 function showSignal(){
 let result=$('answer').textContent,v=parseInt(result),level=id==='wifi_signal'?isNaN(v)?0:v>=-55?4:v>=-67?3:v>=-77?2:1:Number(result.match(/Bars (\d)/)?.[1]||0)
 Array.from(bars.children).forEach((e,i)=>e.classList.toggle('active',i<level))
 $('caption').textContent=['NO SIGNAL REPORTED','WEAK','FAIR','GOOD','STRONG'][level]
 }
 let observer=new MutationObserver(showSignal);observer.observe($('answer'),{childList:true});cleanup.push(()=>observer.disconnect());showSignal()
 }
}

