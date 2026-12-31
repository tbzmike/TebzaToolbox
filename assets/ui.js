
const $=id=>document.getElementById(id),app=$('app'),N=window.Native||{read(){},enabled(){return false},toggle(){},copy(){},torch(){}}
let fav=JSON.parse(localStorage.fav||'[]'),recent=JSON.parse(localStorage.recent||'[]'),filter='All',q='',live={}
window.current=null
window.moreAppsOpen=false
const symbols=['◎','◉','∠','∿','☀','◌','△','↻','↗','◍','ϟ','☼','◻','╫']
function home(){leave();app.classList.remove('usingTool');delete app.dataset.tool;
 current=null;window.moreAppsOpen=false;N.enterTool?.('');N.read(0)
 app.innerHTML='<header><div class="brand"><span>'+svg('<rect x="2" y="7" width="20" height="14" rx="3"/><path d="M8 7V4h8v3M2 13h20M12 11v5"/>')+'</span>Tebza Toolbox<button aria-label="Appearance" id="theme">'+themeIcon+'</button></div><div id="themes"></div><div class="search">'+svg(icons.magnifier)+'<input type="search" id="query" placeholder="Find a tool or unit"></div></header><nav></nav><div id="results"></div>'
 $('theme').onclick=appearance
 $('query').value=q;$('query').oninput=e=>{q=e.target.value;filter='All';render()}
 render();scrollTo(0,window.lastY||0)
}
function render(){
 const cats=['Live','Camera','Outdoors','Sound','Daily','Connect','Device','Workshop','Convert','Everyday','Text & data'],keys=['All','★ Saved','Recent',...cats],nav=document.querySelector('nav')
 nav.innerHTML=keys.slice(0,3).map(k=>'<button class="'+(k===filter?'on':'')+'">'+k+'</button>').join('')
 Array.from(nav.children).forEach((b,i)=>b.onclick=()=>{filter=keys[i];render()})
 const menu=document.createElement('button')
 menu.innerHTML=svg('<path d="M3 6h18M6 12h12M9 18h6"/>');menu.setAttribute('aria-label','Categories and more')
 if(cats.includes(filter))menu.className='on'
 nav.append(menu)
 document.getElementById('categories')?.remove()
 menu.onclick=()=>{if($('categories'))return $('categories').remove()
 const div=document.createElement('div');div.id='categories'
 for(let k of cats){let b=document.createElement('button');b.textContent=k;if(filter===k)b.className='on';b.onclick=()=>{filter=k;render()};div.append(b)}
 const more=document.createElement('button');more.id='moreApps';more.className='more-apps-menu';more.textContent='More apps by Tebza';more.onclick=showMoreApps;div.append(more)
 const updates=document.createElement('button');updates.id='updates';updates.textContent='Check for updates';updates.onclick=()=>N.openUpdates?.();div.append(updates)
 const changes=document.createElement('button');changes.id='whatsNew';changes.textContent="What's new · 0.2.19";changes.onclick=showToolboxChanges;div.append(changes)
 nav.after(div)}
 let list=filter==='Recent'?recent.map(id=>tools.find(t=>t.id===id)).filter(Boolean):tools.filter(t=>filter==='All'||t.category===filter||filter==='★ Saved'&&fav.includes(t.id))
 const synonyms={horizontal_length:'camera distance forward ground horizontal length measure',camera_scanner:'document scanner page scan paper pdf auto crop perspective',compass:'direction north',magnetic_field:'metal detector magnetometer',light_meter:'lux',spirit_level:'bubble',flashlight:'torch',air_pressure:'barometer',ruler:'measure mm',steel_sheet_mass:'weight',speed:'mph kph',statistics:'mean median average',relative_altitude:'altimeter',file_transfer:'send receive share quick share nearby bluetooth wifi local network pc transfer files',percentage:'percent calculator',percentage_change:'increase decrease difference',find_percentage:'ratio share proportion',discount:'sale savings final price',vat:'tax gross net south africa',remove_vat:'tax reverse gross net',split_bill:'tip restaurant share',unit_price:'shopping per kg litre',compare_prices:'shopping value cheaper cost',overtime_pay:'salary hourly wages',shift_allowance:'night shift salary wages',monthly_budget:'expenses spending income',savings_goal:'save money target date',compound_growth:'investment compounding',simple_interest:'interest loan savings',loan_payment:'amortization repayment instalment',profit_margin:'business gross profit',markup:'business selling price',break_even:'business minimum units',exchange_rate:'currency manual exchange',fuel_cost:'petrol diesel car travel',trip_time:'travel duration arrival',average_speed:'travel distance duration',running_pace:'run min per km',download_time:'internet speed download size',electricity_cost:'power energy electricity kwh',battery_runtime:'battery backup inverter hours',battery_energy:'capacity energy watt hours',dc_power:'voltage current watt',ohms_law:'voltage current resistance circuit',parallel_resistance:'resistor circuit'}
 list=list.filter(t=>q.trim().toLowerCase().split(/\s+/).every(word=>[t.name,t.category,synonyms[t.id],typeof t.definition==='string'?t.definition:''].join(' ').toLowerCase().includes(word)))
 $('results').innerHTML=(filter==='Recent'?['Recent']:cats).map(k=>{
 let items=list.filter(t=>k==='Recent'||t.category===k)
 return items.length?'<h3>'+k+'<em>'+items.length+'</em></h3><div class="grid">'+items.map(tile).join('')+'</div>':''}).join('')||'<p>No tools here yet. Try All or a shorter search.</p>'
 document.querySelectorAll('[data-id]').forEach(b=>b.onclick=()=>openTool(b.dataset.id))
}
const recommendedApps=[
 {id:'edgeswitch',name:'EdgeSwitch',detail:'Search apps, settings and shortcuts, and switch between apps from a sidebar.',ink:'#167c73',icon:'<rect x="3" y="3" width="18" height="18" rx="4"/><path d="M7 7v10M11 7h6M11 12h6M11 17h6"/>'},
 {id:'tebza_ir',name:'Tebza IR',detail:'Control compatible TVs, home theatre systems and other devices.',ink:'#2164ce',icon:'<rect x="7" y="3" width="10" height="18" rx="3"/><circle cx="12" cy="8" r="1.5"/><path d="M10 12h4M12 15h.01M12 18h.01"/>'},
 {id:'smart_s_launcher',name:'Smart S Launcher',detail:'A fast, search-focused Android home screen for apps and contacts.',ink:'#8c4bc3',icon:'<path d="m3 10 9-7 9 7v10H3z"/><circle cx="11" cy="13" r="3"/><path d="m13 15 3 3"/>'}
]
function showToolboxChanges(){
 window.lastY=scrollY;leave();current=null;window.moreAppsOpen=true;N.enterTool?.('');N.read(0);app.classList.remove('usingTool');delete app.dataset.tool
 app.innerHTML='<div class="row"><button id="back">‹ Toolbox</button></div><h1>What is new · 0.2.19</h1><p>Smart Select now rejects inaccurate paragraph-sized character locations. Each actual selected grapheme is highlighted with one readable translucent overlay. Drag handles from letters to words and lines; Copy and Share match the highlighted text. Tap coarse native text for labelled local English live OCR, where available. Protected content remains protected.</p><h3>Previous · 0.2.18</h3><p>Added WhatsApp storage cleaner: grant exact media folders; preview, protect, select exact duplicates, move to reversible trash, restore verified backups, copy and archive. No chat history or backups are touched. Nothing scans or deletes automatically.</p><h3>Previous · 0.2.17</h3><p>Smart Select / Select Text now draws directly over your live app. Choose a rectangle, oval or freehand lasso; move or resize the shape. Capture only the chosen region as an image. Tap Text to highlight actual exposed words on the live screen, drag selection handles, then Copy or Share directly. Offline OCR is only a labelled fallback when native text is unavailable. Protected apps stay protected.</p><p>Automatic in-app updates from 0.2.13 remain enabled according to your settings.</p><button id="newUpdater">Open app updates</button><h3>Previous release · 0.2.12</h3><p>Tap a tool to try its improvements.</p><div id="changeRows"></div>'
 $('newUpdater').onclick=()=>N.openUpdates?.();
 const rows=[['whatsapp_storage_cleaner','Review local media, exact duplicate picks and reversible trash'],['select_text_on_screen','One-shot screen capture, adjustable image crop and local text recognition'],['pdf_editor','Visual PDF preview with pen, highlight, box and text marks'],['camera_scanner','Horizontal and vertical fold correction, precision corner magnifier and optional automatic capture'],['notes','Multiple local notes with titles, word counts and export'],['checklist','Multiple local lists, progress, editing, filtering and undo'],['counter','Named counters, custom step, undo and history'],['horizontal_length','Measured reference angle calibration and reading sensitivity'],['countdown_timer','Quick timer presets'],['stopwatch','Export lap readings']]
 for(const [id,detail] of rows){const t=tools.find(x=>x.id===id),b=document.createElement('button');b.className='more-app-card';b.innerHTML='<span class="more-app-symbol">'+svg(icons[id])+'</span><span class="more-app-copy"><span class="more-app-name">'+t.name+'</span><span class="more-app-detail">'+detail+'</span></span>';b.onclick=()=>openTool(id);$('changeRows').append(b)}
 $('back').onclick=home;scrollTo(0,0)
}
function showMoreApps(){
 window.lastY=scrollY;leave();current=null;window.moreAppsOpen=true;N.enterTool?.('');N.read(0)
 app.classList.remove('usingTool');delete app.dataset.tool
 app.innerHTML='<div class="row"><button id="back">‹ Toolbox</button></div><h1>More apps by Tebza</h1><p>Discover more free-to-download Android apps from the same developer.</p><div class="more-apps-list">'+recommendedApps.map(a=>'<button class="more-app-card" data-recommendation="'+a.id+'"><span class="more-app-symbol" style="--ink:'+a.ink+'">'+svg(a.icon)+'</span><span class="more-app-copy"><span class="more-app-name">'+a.name+'</span><span class="more-app-detail">'+a.detail+'</span><span class="more-app-link">View latest release ↗</span></span></button>').join('')+'</div><p>Choose an app to open its official GitHub release page in your browser.</p>'
 $('back').onclick=home
 app.querySelectorAll('[data-recommendation]').forEach(b=>b.onclick=()=>N.openRecommendation?.(b.dataset.recommendation))
 scrollTo(0,0)
}
function openTool(id){leave();window.moreAppsOpen=false;
 let t=tools.find(t=>t.id===id);if(!t)return home()
 if(!current)window.lastY=scrollY;current=t;N.enterTool?.(id);live={points:[]};recent=[id,...recent.filter(x=>x!==id)].slice(0,12);localStorage.recent=JSON.stringify(recent)
 app.innerHTML='<div class="row"><button id="back">‹ Toolbox</button><button id="save"></button></div><h1>'+t.name+'</h1><div id="body"></div><section><small id="caption">RESULT</small><strong id="answer">Enter values</strong><div id="detail"></div></section><div class="row"><button id="copy">Copy</button><button id="link">Copy link</button></div><footer><button id="expose"></button><p>EdgeSwitch can find this tool by name. The launcher icon is optional and only adds an app drawer entry.</p></footer>'
 $('back').onclick=home
 const star=()=>{$('save').classList.toggle('faved',fav.includes(id));$('save').textContent=fav.includes(id)?'★ Saved':'☆ Save'}
 star();$('save').onclick=()=>{fav=fav.includes(id)?fav.filter(x=>x!==id):[id,...fav];localStorage.fav=JSON.stringify(fav);star()}
 const show=on=>$('expose').textContent=on?'Remove launcher icon':'+ Add launcher icon'
 show(N.enabled(id));$('expose').onclick=()=>show(N.toggle(id))
 $('link').onclick=()=>N.copy('tebzatools://open/'+id)
 $('copy').onclick=()=>N.copy($('answer').textContent+'\n'+$('detail').textContent)
 let d=t.definition;N.read(0)
 if(id==='colour_detector'){colourStudio();finishEntry();scrollTo(0,0);return}
 if(t.category==='Everyday'){everydayTool(t);readyTool(t);finishEntry();scrollTo(0,0);return}
 if(typeof d==='string')unit(t.name,d)
 else if(Array.isArray(d))formula(d)
 else if(typeof d==='function')textTool(d)
 else if(typeof d==="number")meter(d);else extra(t)
 readyTool(t);moreControls(id);if(typeof d==='string')unitCards();finishEntry()
 scrollTo(0,0)
}
function notice(s,detail=''){if(!$('answer'))return;
 if($('switch'))$('switch').classList.toggle('lit',s==='On')
 if(current?.id==='battery_monitor'&&/^[0-9]+%/.test(s)){$('body').innerHTML='<canvas class="instrument" width="680" height="390"></canvas>';dial($('body').firstChild,parseInt(s)/100,s.split(' ')[0],s.includes('Plugged')?'Plugged in':'On battery')}
 if(typeof s==='string'&&s.includes('sensor is unavailable')){let canvas=$('body').querySelector('canvas');if(canvas)canvas.hidden=true;for(let id of ['hold','reset'])if($(id))$(id).hidden=true;$('caption').textContent='SENSOR UNAVAILABLE';$('answer').textContent='Your phone does not report this sensor.';$('detail').textContent='See Sensor inventory for available hardware.';return}
 $('answer').textContent=s;$('detail').textContent=detail}
const fmt=x=>Number.isFinite(x)?String(Number(x.toPrecision(10))):'Check values'
function unit(name,d){
 const pairs=d.split(' ').map(s=>s.split(':')),k=pairs.map(p=>+p[1]),o=pairs.map(p=>'<option>'+p[0]+'</option>').join('')
 $('body').innerHTML='<input type="number" step="any" id="value" value="1"><div class="row"><select id="from">'+o+'</select><button id="swap">⇄</button><select id="to">'+o+'</select></div>'
 const a=$('from'),b=$('to');b.selectedIndex=1
 function update(){
 let x=$('value').valueAsNumber,i=a.selectedIndex,j=b.selectedIndex
 if(!Number.isFinite(x))return notice('Enter a value')
 if(name==='Temperature'&&x<[-273.15,-459.67,0][i]||name==='Fuel economy'&&x<=0)return notice('Outside valid range')
 const row=n=>fmt(convert(name,x,i,n,k))+' '+pairs[n][0]
 notice(row(j),pairs.map((p,n)=>n===i||n===j?'':row(n)).filter(Boolean).join('\n'))
 }
 $('swap').onclick=()=>{let n=a.selectedIndex;a.selectedIndex=b.selectedIndex;b.selectedIndex=n;update()}
 $('body').oninput=update;update()
}
function formula([labels,fn,u='']){
 const fields=labels.split(',')
 $('body').innerHTML=fields.map(l=>{let [s,v]=l.split('=');return '<label>'+s.replace(' #','')+'<input type="number" step="any" value="'+(v||'')+'"></label>'}).join('')
 $('body').oninput=()=>{
 let a=Array.from($('body').querySelectorAll('input'),i=>i.valueAsNumber)
 if(a.some(x=>!Number.isFinite(x)))return notice('Enter all values')
 const signed={percentage:[0,1],percentage_change:[0,1],find_percentage:[0,1],compound_growth:[1],simple_interest:[1],markup:[1],slope:[0],height_estimate:[1]}[current?.id]||[]
 if(a.some((x,i)=>x<0&&!signed.includes(i)||fields[i].includes('#')&&(!Number.isInteger(x)||x<1)))return notice('Check values','Use valid ranges and whole positive counts.')
 let r=fn(...a),result=typeof r==='number'?[r]:Object.values(r||{})
 if(!result.length||result.some(x=>!Number.isFinite(x)))return notice('Check values','Check the range and any zero divisors.')
 if(typeof r==='number')return notice(fmt(r),u)
 notice(Object.entries(r).map(([k,v])=>k+'  '+fmt(v)).join('\n'))
 }
}
function textTool(fn){
 let hint={statistics:'Numbers separated by commas or spaces',roman_numerals:'Whole number from 1 to 3999',number_bases:'Integer, 0x hex or 0b binary',json_formatter:'Enter JSON'}[current.id]||'Type or paste here'
 $('body').innerHTML='<textarea id="text" placeholder="'+hint+'" maxlength="50000"></textarea><div class="row"><button id="clear">Clear</button><button class="gold" id="run">Run</button></div>'
 $('run').onclick=()=>{let v=$('text').value;if(!v.trim()&&current?.id!=='word_count')return notice('Enter text');try{notice(fn(v))}catch(e){notice('Invalid input',hint)}}
 $('clear').onclick=()=>{$('text').value='';if(current?.id==='word_count')$('run').click();else notice('Enter text')};if(current?.id==='word_count')$('run').click();else notice('Enter text')
}


function meter(d){
 const body=$('body');$('caption').textContent='LIVE'
 notice('Waiting for sensor…')
 if(d===-2){body.innerHTML='<button id="switch">Toggle torch</button>';$('switch').onclick=()=>N.torch();notice('Off','Switches off when you leave.');window.strength=(max,now)=>{if(!document.getElementById('power')&&current?.id==='flashlight'){body.insertAdjacentHTML('beforeend','<label>Brightness<input type=range min=1 max='+max+' value='+now+' id=power></label>');$('power').onchange=()=>N.action('power',$('power').value)}}}
 if(d===-3){body.innerHTML='<div id="paper"></div><p>Choose colour</p><input id="colour" type="color" value="#ffffff">';$('colour').oninput=()=>{$('paper').style.background=$('colour').value;notice(describeColour(asRGB($('colour').value)),'Tap the panel for full screen.');$('paper').onclick=()=>$('paper').classList.toggle('fullPaper')};$('colour').oninput()}
 if(d===-4){
 body.innerHTML='<p>Match the orange line to 50 mm on a physical ruler. Calibration is saved on this device.</p><div id="ticks"></div><div style="height:5px;background:#ee8d31" id="bar"></div><input type="range" id="cal" min="2" max="6" step=".005">'
 $('cal').value=localStorage.mm||3.78
 function draw(){let k=+$('cal').value,n=Math.floor($('ticks').clientWidth/k);$('bar').style.width=50*k+'px';$('ticks').innerHTML=Array.from({length:n+1},(_,i)=>'<i style="left:'+i*k+'px;height:'+(i%10?i%5?12:20:44)+'px">'+(i%10?'':i/10)+'</i>').join('');notice(n+' mm',localStorage.mm?'Scale in centimetres · recheck after display changes':'Calibrate before measuring')}
 $('cal').oninput=()=>{localStorage.mm=$('cal').value;draw()};draw()
 }
 if(d>0){
 body.innerHTML='<canvas width="600" height="330"></canvas><div class="row"><button id="hold">Hold</button><button id="reset">Reset</button></div><p>'+({19:'Start walking. Counts from the first step sensor update.',102:'Reset away from metal. Only magnetic field changes are detected.',209:'Hold upright. Reset on the first edge, then rotate to the other edge.',11:'Magnetic north · keep flat and away from magnets. Move in a figure eight if unreliable.',1:'Place the phone face up. A camera bump can affect the reading.',2:'Measures magnetic field, not all metals. Keep away from magnetic cases.',106:'Relative to starting pressure. Weather changes cause drift. Reset to zero.',9:'Tilt from horizontal. Keep the phone still.',8:'Some phones report only near or far.'}[d]||'Readings depend on your phone’s sensors.')+'</p>'
 $('hold').onclick=()=>{live.hold=!live.hold;if(d===19)live.stepLast=null;$('hold').textContent=live.hold?'Resume':'Hold';N.read(live.hold?0:d)}
 if(d===19){
  body.insertAdjacentHTML('beforeend','<label for="stepStride">Measured step length (cm)</label><input id="stepStride" inputmode="decimal" type="number" min="20" max="150" value="70"><label for="stepWeight">Body weight (kg, optional)</label><input id="stepWeight" inputmode="decimal" type="number" min="20" max="300" placeholder="For rough walking energy"><p id="stepStats">Distance: 0 m</p><p>Counts while the tool is active. Distance uses your step length; walking energy is a rough estimate, not a health measurement.</p>')
  let stride=$('stepStride'),weight=$('stepWeight')
  stride.value=localStorage.stepStride||'70';stride.oninput=()=>{if(stride.valueAsNumber>=20&&stride.valueAsNumber<=150)localStorage.stepStride=stride.value;stepStats(live.stepTotal||0)}
  weight.oninput=()=>stepStats(live.stepTotal||0)
  onLive(()=>{live.stepLast=null},()=>{live.stepLast=null})
 }
 $('reset').onclick=()=>{live={points:[]};$('hold').textContent='Hold';if(d===19)stepStats(0);N.read(d)}
 }
 N.read(d)
}
function stepStats(steps){
 let stride=$('stepStride'),weight=$('stepWeight'),out=$('stepStats');if(!stride||!out)return
 let k=stride.valueAsNumber,kg=weight.valueAsNumber
 if(!(k>=20&&k<=150)){out.textContent='Enter a measured step length of 20–150 cm.';return}
 let m=steps*k/100;out.textContent='Distance: '+(m<1000?m.toFixed(1)+' m':(m/1000).toFixed(3)+' km')+(kg>=20&&kg<=300?' · Walking energy: approx. '+(kg*m/1000*.5).toFixed(1)+' kcal':'')
}
function sample(d,x,y,z,a){
 if(!current||current.definition!==d||live.hold)return
 let g=h(x,y,z),v=x,u={11:'°',1:'°',9:'°',2:'µT',5:'lux',6:'hPa',106:'m',4:'°/s',10:'m/s²',8:'cm'}[d]
 if(d===21){if(x<=0)return notice('Waiting for a valid reading');u='bpm'};if(d===13)u="°C";if(d===12)u="% RH"
 if(d===101){v=g/9.80665;u="g"}
 if(d===19){if(!Number.isFinite(x)||x<0)return;live.stepTotal=live.stepTotal||0;if(live.stepLast!=null&&x>=live.stepLast)live.stepTotal+=x-live.stepLast;live.stepLast=x;v=live.stepTotal;u="steps";stepStats(v)}
 if(d===110){v=g;u="m/s²"}
 if(d===102){if(!live.ref)live.ref=g;v=g-live.ref;u="µT change"}
 if(d===109){v=Math.atan2(x,y)*180/pi;u="°"}
 if(d===209){let angle=Math.atan2(x,y)*180/pi;if(live.zero==null)live.zero=angle;v=(angle-live.zero+540)%360-180;u="° from start"}
 if(d===106){live.base=live.base||x;v=44330*(1-(x/live.base)**0.190295)}
 if(d===1||d===9)v=Math.atan2(h(x,y),Math.abs(z))*180/pi
 if(d===2||d===10)v=g
 if(d===4)v=g*180/pi
 if(!Number.isFinite(v))return
 let p=live.points;p.push(v);if(p.length>90)p.shift()
 let min=Math.min(...p),max=Math.max(...p)
 notice(v.toFixed(2)+' '+u,d===11?['North','North-east','East','South-east','South','South-west','West','North-west'][Math.round(x/45)%8]+(a<=1?' · Low accuracy':' · Magnetic'):d===1?'X '+(Math.atan2(x,Math.abs(z))*180/pi).toFixed(1)+'°   Y '+(Math.atan2(y,Math.abs(z))*180/pi).toFixed(1)+'°':'Recent min '+min.toFixed(2)+'   max '+max.toFixed(2))
 if(instrument(d,v,x,y,z,p,a))return
 let c=document.querySelector('canvas').getContext('2d');c.clearRect(0,0,680,440);c.save();c.translate(340,220);c.scale(1.26,1.26);c.strokeStyle='#14765e';c.fillStyle='#103936';c.lineWidth=4
 function circle(x,y,r,fill){c.beginPath();c.arc(x,y,r,0,2*pi);fill?c.fill():c.stroke()}
 if([109,209,11].includes(d)){c.save();if(d===11)c.rotate(-x*pi/180);for(let i=0;i<72;i++){c.lineWidth=i%3===0?3:1;c.beginPath();c.moveTo(0,-157);c.lineTo(0,i%3===0?-170:-162);c.stroke();c.rotate(pi/36)}c.restore()}
 if(d===109||d===209){circle(0,0,145);c.rotate(-v*pi/180);c.beginPath();c.moveTo(0,0);c.lineTo(0,115);c.stroke();circle(0,115,16,true)}else if(d===11){circle(0,0,150);c.rotate(-x*pi/180);c.textAlign='center';c.font='bold 32px sans-serif';for(let l of 'NESW'){c.fillText(l,0,-108);c.rotate(pi/2)}c.fillStyle='#e97639';c.beginPath();c.moveTo(0,-94);c.lineTo(22,20);c.lineTo(-22,20);c.fill();circle(0,0,10,true)}
 else if(d===1){circle(0,0,148);circle(0,0,32);c.lineWidth=1;c.beginPath();c.moveTo(-148,0);c.lineTo(148,0);c.moveTo(0,-148);c.lineTo(0,148);c.stroke();c.fillStyle=v<1?'#0eb174':'#2164ce';$('answer').textContent=v<1?'Level':v.toFixed(1)+'° from level';let k=120/Math.max(h(x,y),1);circle(-x*k,y*k,23,true)}
 else{c.beginPath();p.forEach((r,i)=>c.lineTo(-290+i*580/89,110-(r-min)*220/Math.max(.01,max-min)));c.stroke()}
 c.restore()
}
window.onresize=()=>{if(current&&current.id==="ruler")meter(-4)}
home()

