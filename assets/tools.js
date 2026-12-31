
const tools=[], group=(category,entries)=>Object.entries(entries).forEach(([name,definition])=>tools.push({name,category,id:name.toLowerCase().replace(/[^a-z0-9]+/g,'_'),definition}))
group('Live',{Compass:11,'Spirit level':1,Inclinometer:9,'Magnetic field':2,'Light meter':5,'Air pressure':6,'Relative altitude':106,'Rotation speed':4,'Linear acceleration':10,'Proximity sensor':8,'Battery monitor':-1,Flashlight:-2,'Screen light':-3,Ruler:-4})
group('Convert',{
Length:'m:1 km:1000 cm:0.01 mm:0.001 µm:0.000001 in:0.0254 ft:0.3048 yd:0.9144 mi:1609.344 nmi:1852',
Mass:'kg:1 g:0.001 mg:0.000001 t:1000 lb:0.45359237 oz:0.028349523125 stone:6.35029318',
Temperature:'°C:1 °F:1 K:1',
Speed:'km/h:1 m/s:3.6 mph:1.609344 knots:1.852',
Area:'m²:1 km²:1e6 cm²:0.0001 mm²:1e-6 ha:10000 ft²:0.09290304 acre:4046.8564224',
Volume:'L:1 mL:0.001 m³:1000 US-gal:3.785411784 UK-gal:4.54609 US-cup:0.2365882365',
Time:'s:1 ms:0.001 min:60 h:3600 days:86400 weeks:604800',
Pressure:'Pa:1 kPa:1000 bar:1e5 mbar:100 psi:6894.757293 atm:101325 torr:133.322368421',
Energy:'J:1 kJ:1000 Wh:3600 kWh:3600000 kcal:4184 BTU:1055.05585',
Power:'W:1 kW:1000 MW:1e6 hp:745.699872 BTU/h:0.29307107',
Force:'N:1 kN:1000 lbf:4.448221615 kgf:9.80665',
Torque:'N·m:1 N·cm:0.01 lb·ft:1.355817948 lb·in:0.112984829',
Angle:'°:1 rad:57.29577951308232 turn:360 grad:0.9',
Frequency:'Hz:1 kHz:1000 MHz:1e6 GHz:1e9 rpm:0.016666666666666666',
'Digital storage':'B:1 bit:0.125 kB:1000 MB:1e6 GB:1e9 TB:1e12 KiB:1024 MiB:1048576 GiB:1073741824 TiB:1099511627776',
'Data rate':'Mbps:1 kbps:0.001 Gbps:1000 MB/s:8 MiB/s:8.388608',
'Electric current':'A:1 mA:0.001 µA:1e-6 kA:1000',
Voltage:'V:1 mV:0.001 µV:1e-6 kV:1000',
Resistance:'Ω:1 kΩ:1000 MΩ:1e6 mΩ:0.001',
Capacitance:'F:1 mF:0.001 µF:1e-6 nF:1e-9 pF:1e-12',
Density:'kg/m³:1 g/cm³:1000 kg/L:1000 lb/ft³:16.018463374',
Acceleration:'m/s²:1 g:9.80665 ft/s²:0.3048',
Illuminance:'lux:1 foot-candle:10.763910417 phot:10000',
'Fuel economy':'L/100km:1 km/L:100 mpg-US:235.214583 mpg-UK:282.480936',
'Cooking measures':'mL:1 tsp:5 tbsp:15 metric-cup:250 US-cup:236.5882365 L:1000',
'Flow rate':'L/min:1 L/s:60 m³/h:16.66666666666667 US-gal/min:3.785411784'
})
const pi=Math.PI,h=Math.hypot,sq=Math.sqrt,ceil=Math.ceil
group('Everyday',{
'Percentage':['Percentage,Amount',(p,a)=>a*p/100],
'Percentage change':['Old value,New value',(a,b)=>100*(b-a)/Math.abs(a),'%'],
'Find percentage':['Part,Total',(a,b)=>100*a/b,'%'],
'Discount':['Price,Discount %',(p,d)=>d<=100?{'Pay':p*(1-d/100),Save:p*d/100}:NaN],
'VAT':['Net price,VAT %=15',(p,v)=>({VAT:p*v/100,Gross:p*(1+v/100)})],
'Remove VAT':['Gross price,VAT %=15',(p,v)=>({Net:p/(1+v/100),VAT:p*v/(100+v)})],
'Split bill':['Bill,People #=2,Tip %=10',(a,b,c)=>a*(1+c/100)/b,'per person'],
'Unit price':['Price,Quantity',(a,b)=>a/b,'per unit'],
'Compare prices':['Price A,Quantity A,Price B,Quantity B',(a,b,c,d)=>({'A per unit':a/b,'B per unit':c/d,'Difference per unit':Math.abs(a/b-c/d)})],
'Overtime pay':['Hourly rate,Hours,Multiplier=1.5',(a,b,c)=>a*b*c,'gross'],
'Shift allowance':['Hourly rate,Hours,Allowance %',(a,b,c)=>({Allowance:a*b*c/100,'Including base':a*b*(1+c/100)})],
'Monthly budget':['Income,Fixed costs,Other spending',(a,b,c)=>a-b-c,'remaining'],
'Savings goal':['Goal,Already saved,Monthly saving',(a,b,c)=>a<=b?0:c>0?ceil((a-b)/c):NaN,'months'],
'Compound growth':['Initial value,Annual rate %,Years #',(a,b,c)=>b>=-100?a*(1+b/100)**c:NaN,'annual compounding'],
'Simple interest':['Principal,Annual rate %,Years',(a,b,c)=>a*b*c/100,'interest'],
'Loan payment':['Principal,Annual rate %,Months #',(a,b,c)=>b?a*b/1200/(1-(1+b/1200)**(-c)):a/c,'monthly · fixed rate, no fees'],
'Profit margin':['Cost,Selling price',(a,b)=>(b-a)*100/b,'%'],
'Markup':['Cost,Markup %',(a,b)=>b>=-100?a*(1+b/100):NaN,'selling price'],
'Break even':['Fixed costs,Price per unit,Cost per unit',(a,b,c)=>b>c?ceil(a/(b-c)):NaN,'units'],
'Exchange rate':['Amount,Target units per 1 source unit',(a,b)=>a*b,'manual rate'],
'Fuel cost':['Distance km,L per 100 km,Price per litre',(a,b,c)=>({Litres:a*b/100,Cost:a*b*c/100})],
'Trip time':['Distance km,Average km/h',(a,b)=>a/b*60,'minutes'],
'Average speed':['Distance km,Duration min',(a,b)=>60*a/b,'km/h'],
'Running pace':['Distance km,Duration min',(a,b)=>60*b/a,'seconds per km'],
'Download time':['Size MB,Speed Mbps',(a,b)=>a*8/b,'seconds · ideal'],
'Electricity cost':['Watts,Hours per day,Days #=30,Cost per kWh',(a,b,c,d)=>({'kWh':a*b*c/1000,Cost:a*b*c*d/1000})],
'Battery runtime':['Capacity Wh,Load W,Efficiency %=85',(a,b,c)=>c<=100?a*c/100/b:NaN,'hours · estimate'],
'Battery energy':['Capacity mAh,Nominal volts',(a,b)=>a*b/1000,'Wh'],
'DC power':['Volts,Amps',(a,b)=>a*b,'W'],
'Ohms law':['Volts,Resistance Ω',(a,b)=>({Amps:a/b,Watts:a*a/b})],
'Parallel resistance':['R1 Ω,R2 Ω',(a,b)=>a===0||b===0?0:a*b/(a+b),'Ω']
})
group('Workshop',{
'Rectangle':['Width,Height',(a,b)=>({Area:a*b,Perimeter:2*(a+b),Diagonal:h(a,b)})],
'Circle':['Radius',a=>({Area:pi*a*a,Circumference:2*pi*a,Diameter:2*a})],
'Triangle':['Side A,Side B,Side C',(a,b,c)=>{let p=(a+b+c)/2;return p>Math.max(a,b,c)?{Area:sq(p*(p-a)*(p-b)*(p-c)),Perimeter:2*p}:NaN}],
'Right triangle':['Base,Height',(a,b)=>({Hypotenuse:h(a,b),Area:a*b/2,'Angle °':Math.atan2(b,a)*180/pi})],
'Trapezoid':['Parallel side A,Parallel side B,Height',(a,b,c)=>(a+b)*c/2,'square units'],
'Ellipse':['Full width,Full height',(a,b)=>pi*a*b/4,'square units'],
'Regular polygon':['Sides #=6,Side length',(n,s)=>n>=3?{Area:n*s*s/4/Math.tan(pi/n),Perimeter:n*s}:NaN],
'Circular sector':['Radius,Angle °',(r,a)=>a<=360?{Area:pi*r*r*a/360,Arc:pi*r*a/180}:NaN],
'Box volume':['Length,Width,Height',(a,b,c)=>({Volume:a*b*c,Surface:2*(a*b+a*c+b*c)})],
'Cylinder':['Radius,Height',(a,b)=>({Volume:pi*a*a*b,Surface:2*pi*a*(a+b)})],
'Sphere':['Radius',r=>({Volume:4*pi*r**3/3,Surface:4*pi*r*r})],
'Cone':['Radius,Height',(r,b)=>({Volume:pi*r*r*b/3,Surface:pi*r*(r+h(r,b))})],
'Slope':['Rise,Run',(a,b)=>({'Grade %':100*a/b,'Angle °':Math.atan(a/b)*180/pi,Length:h(a,b)})],
'Tank capacity':['Inside diameter cm,Height cm',(a,b)=>pi*a*a*b/4000,'litres · cylinder'],
'Concrete volume':['Length m,Width m,Depth mm,Waste %=5',(a,b,c,d)=>a*b*c/1000*(1+d/100),'m³'],
'Tiles':['Area m²,Tile width mm,Tile length mm,Waste %=10',(a,b,c,d)=>ceil(a*1e6/b/c*(1+d/100)),'tiles · area estimate'],
'Paint quantity':['Area m²,Coats #=2,Coverage m² per litre=10',(a,b,c)=>a*b/c,'litres'],
'Steel sheet mass':['Length m,Width m,Thickness mm',(a,b,c)=>a*b*c*7.85,'kg · 7850 kg/m³'],
'Round bar mass':['Diameter mm,Length m',(a,b)=>pi*(a/2000)**2*b*7850,'kg · solid steel'],
'Cut list':['Stock length mm,Piece length mm,Saw kerf mm=2',(a,b,c)=>b>0?Math.floor((a+c)/(b+c)):NaN,'pieces · no end trim'],
'Scale drawing':['Drawing mm,Scale denominator=100',(a,b)=>a*b/1000,'actual metres'],
'Gear ratio':['Driving teeth #,Driven teeth #,Input rpm',(a,b,c)=>({Ratio:b/a,'Output rpm':c*a/b})],
'Screen density':['Width px,Height px,Diagonal in',(a,b,c)=>h(a,b)/c,'ppi'],
'Aspect resize':['Original width,Original height,New width',(a,b,c)=>Math.round(c*b/a),'new height'],
'Production rate':['Units,Elapsed minutes',(a,b)=>60*a/b,'units per hour'],
'Takt time':['Available minutes,Required units #',(a,b)=>60*a/b,'seconds per unit'],
'Reject rate':['Rejected units,Total units #',(a,b)=>a<=b?100*a/b:NaN,'%']
})


const lines=t=>t.split(/\r?\n/),num=t=>{let a=t.trim().split(/[,\s]+/).filter(Boolean).map(Number);if(!a.length||!a.every(Number.isFinite))throw Error();return a}
group('Text & data',{
'Word count':t=>(t.length?lines(t).length:0)+' lines  ·  '+(t.trim()?t.trim().split(/\s+/).length:0)+' words  ·  '+Array.from(t).length+' characters',
'Case changer':t=>t.toUpperCase()+'\n\n'+t.toLowerCase()+'\n\n'+t.toLowerCase().replace(/\b[a-z]/g,c=>c.toUpperCase()),
'Remove duplicates':t=>[...new Set(lines(t))].join('\n'),
'Sort lines':t=>lines(t).sort((a,b)=>a.localeCompare(b,undefined,{numeric:true})).join('\n'),
'Clean spacing':t=>t.trim().replace(/[ \t]+/g,' ').replace(/\n{3,}/g,'\n\n'),
'Number lines':t=>lines(t).map((s,i)=>i+1+'. '+s).join('\n'),
'Reverse text':t=>Array.from(t).reverse().join(''),
'URL encode':t=>encodeURIComponent(t),
'URL decode':t=>decodeURIComponent(t),
'Base64 encode':t=>btoa(unescape(encodeURIComponent(t))),
'Base64 decode':t=>decodeURIComponent(escape(atob(t))),
'JSON formatter':t=>JSON.stringify(JSON.parse(t),null,2),
'Extract emails':t=>[...new Set(t.match(/[\w.+-]+@[\w.-]+\.[a-z]{2,}/gi)||[])].join('\n')||'No matches',
'Extract links':t=>(t.match(/https?:\/\/[^\s<>"]+/gi)||[]).join('\n')||'No matches',
'Number bases':t=>{let v=Number(t);if(!Number.isSafeInteger(v))throw Error();return 'Decimal  '+v+'\nBinary  '+v.toString(2)+'\nOctal  '+v.toString(8)+'\nHex  '+v.toString(16).toUpperCase()},
'Statistics':t=>{let a=num(t).sort((a,b)=>a-b),n=a.length,s=a.reduce((a,b)=>a+b);return 'Count  '+n+'\nSum  '+s+'\nMean  '+s/n+'\nMedian  '+(a[n>>1]+a[(n-1)>>1])/2+'\nRange  '+(a[n-1]-a[0])},
'Roman numerals':t=>{let v=Number(t),s='';if(!Number.isInteger(v)||v<1||v>3999)throw Error();for(let [n,l] of [[1000,'M'],[900,'CM'],[500,'D'],[400,'CD'],[100,'C'],[90,'XC'],[50,'L'],[40,'XL'],[10,'X'],[9,'IX'],[5,'V'],[4,'IV'],[1,'I']])while(v>=n){v-=n;s+=l}return s},
'Pick a line':t=>{let a=lines(t).filter(s=>s.trim());return a[Math.floor(Math.random()*a.length)]},
'Shuffle list':t=>{let a=lines(t);for(let i=a.length-1;i>0;i--){let j=Math.floor(Math.random()*(i+1));[a[i],a[j]]=[a[j],a[i]]}return a.join('\n')}
})
function convert(name,x,i,j,k){
if(i===j)return x
if(name==='Temperature'){let c=[x,(x-32)*5/9,x-273.15][i];if(c< -273.15000001)return NaN;return [c,c*9/5+32,c+273.15][j]}
if(name==='Fuel economy'){if(x<=0)return NaN;let l=i?k[i]/x:x;return j?k[j]/l:l}
return x*k[i]/k[j]
}
if(typeof module!=='undefined')module.exports={tools,convert}


const more=(category,names)=>group(category,Object.fromEntries(names.split('|').map(n=>[n,{}])))
group('Live',{'Heart rate':21,'Room temperature':13,'Humidity':12,'Step counter':19,'G force':101,'Vibration meter':110,'Pendulum':109,'Metal detector':102,'Protractor':209})
more('Outdoors','GPS speedometer|My location|Path tracker|GPS camera|Height estimate|Distance estimate|Horizontal length')
more('Camera','Magnifier|Mirror|Night camera|Colour detector|QR scanner|Text scanner|ASCII camera|Camera scanner|Motion capture|Stop motion|Photo editor|QR generator')
more('Sound','Sound meter|Instrument tuner|Voice recorder|Microphone|Tone generator|Metronome|Music player|Audio editor|Text to speech|Speech to text')
more('Daily','Calculator|Stopwatch|Countdown timer|Notes|Checklist|Counter|Day counter|Random number|Morse code|Paint|Scribble pad|Reminder|BMI|RPM meter')
more('Device','Sensor inventory|Device info|Screen recorder|WiFi signal|Mobile signal|Network speed|IR remote|Bluetooth controller|File locker|PDF editor|Document editor|Spreadsheet|Slides')
more('Connect','File transfer|Walkie talkie|WiFi call|IP camera|Music group|Device control')


tools.splice(tools.findIndex(t=>t.id==="screen_recorder")+1,0,{name:"Smart Select / Select Text",category:"Device",id:"select_text_on_screen",definition:{}})
tools.splice(tools.findIndex(t=>t.id==="file_locker")+1,0,{name:"WhatsApp storage cleaner",category:"Device",id:"whatsapp_storage_cleaner",definition:{}})
