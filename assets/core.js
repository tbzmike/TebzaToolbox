try{if(window.Native?.old&&!localStorage.migrated){let v=JSON.parse(JSON.parse(Native.old()));if(v)v.forEach((x,i)=>{if(x)localStorage[["fav","recent","mm"][i]]=x});localStorage.migrated="1"}}catch{}

const svg=s=>'<svg viewBox="0 0 24 24">'+s+'</svg>',themeIcon=svg('<circle cx="12" cy="12" r="9"/><path fill="currentColor" d="M12 3a9 9 0 0 1 0 18Z"/>')
let systemDark=matchMedia('(prefers-color-scheme: dark)').matches
function themeChange(dark=systemDark){
 systemDark=dark;let pref=localStorage.theme||'Follow system',d=pref==='Dark'||pref==='Follow system'&&dark
 document.documentElement.className=d?'dark'+(localStorage.black==='1'?' black':''):''
 window.Native?.bars?.(d,localStorage.black==='1')
}
themeChange(window.Native?.dark?.()??systemDark)
matchMedia('(prefers-color-scheme: dark)').addListener(e=>themeChange(e.matches))
function appearance(){
 let panel=$('themes')
 if(panel.innerHTML){panel.innerHTML='';return}
 panel.innerHTML='<h3>Appearance</h3><div class="row">'+['Follow system','Light','Dark'].map(s=>'<button class="'+((localStorage.theme||'Follow system')===s?'on':'')+'">'+s+'</button>').join('')+'</div><p><label><input id="black" type="checkbox"> Pure black in dark mode</label></p>'
 panel.querySelectorAll('button').forEach(b=>b.onclick=()=>{localStorage.theme=b.textContent;themeChange();panel.innerHTML='';appearance()})
 $('black').checked=localStorage.black==='1';$('black').onchange=e=>{localStorage.black=e.target.checked?'1':'0';themeChange()}
}
function tile(t){
 let color=['#2164ce','#067f76','#8c4bc3','#c35922','#287d43','#bd4066'][(tools.indexOf(t)+2*Math.floor(tools.indexOf(t)/3))%6]
 return '<button data-id="'+t.id+'"><b style="--ink:'+color+'">'+svg(icons[t.id])+'</b>'+t.name+(fav.includes(t.id)?'<small>★</small>':'')+'</button>'
}
let cleanup=[],session=0
function leave(){session++;for(let f of cleanup.splice(0))try{f()}catch(e){}}
function later(f,n){let j=setInterval(f,n);cleanup.push(()=>clearInterval(j))}
function stopMedia(){if(window.pauseColour){window.pauseColour();return}if(peerVisibility){peerVisibility(true);return}if(window.current&&cleanup.length){leave();notice('Paused','Reopen the tool to restart.')}}
const button=(title,fn)=>{let b=document.createElement('button');b.textContent=title;b.onclick=async()=>{try{await fn(b)}catch(e){notice('Could not complete',e.message)}};$('body').append(b);return b}
function html(s){$('body').innerHTML=s}
function loadLib(file){return new Promise((ok,no)=>{let s=document.createElement('script');s.onload=ok;s.onerror=no;s.src='vendor/'+file+'.js';document.head.append(s)})}
function writeFile(name,type,blob){
 if(blob.size>24000000)throw Error('Limit 24 MB per export')
 let reader=new FileReader();reader.onload=()=>N.exportFile(name,type,reader.result.split(',')[1]);reader.readAsDataURL(blob)
}

