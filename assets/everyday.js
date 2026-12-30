/* Everyday workbenches — offline, explicit inputs, transparent calculations.
 * The legacy definitions remain available to callers. Each workbench adds its
 * own modes, result cards, examples, validation, and locally saved calculations.
 */
const Everyday=(()=>{
 const currencies=['ZAR','USD','EUR','GBP','BWP','NAD','KES','NGN','INR','CAD','AUD','JPY','CHF','CNY','AED'];
 const n=(id,label,example,opt={})=>({id,label,example,type:'number',min:0,max:1e12,step:'any',...opt});
 const sel=(id,label,example,options,opt={})=>({id,label,example,type:'select',options,default:example,...opt});
 const p=(id,label,example,opt={})=>n(id,label,example,{min:0,max:100,unit:'%',...opt});
 const count=(id,label,example,opt={})=>n(id,label,example,{min:1,max:100000,integer:true,step:1,...opt});
 const signed=(id,label,example,opt={})=>n(id,label,example,{min:-1e12,...opt});
 const field=(x,unit)=>unit?{...x,unit}:x;
 const positive=(id,label,example,opt={})=>n(id,label,example,{exclusiveMin:true,...opt});
 const cash=(id,label,example,opt={})=>n(id,label,example,{money:true,...opt});
 const dec=(v,d=6)=>{if(!Number.isFinite(v))throw Error('Result too large or undefined.');return Number(v.toPrecision(d)).toString()};
 const minorDigits=c=>c==='JPY'?0:2,minorFactor=c=>10**minorDigits(c);
 const money=(v,c)=>{if(!Number.isFinite(v))throw Error('Result too large or undefined.');let d=minorDigits(c);return (v<0?'−':'')+(c==='ZAR'?'R':c+' ')+Math.abs(v).toLocaleString('en-ZA',{minimumFractionDigits:d,maximumFractionDigits:d,useGrouping:false})};
 const unitMoney=(v,c)=>{if(!Number.isFinite(v))throw Error('Result too large or undefined.');let d=minorDigits(c);return (v<0?'−':'')+(c==='ZAR'?'R':c+' ')+Math.abs(v).toLocaleString('en-ZA',{minimumFractionDigits:d,maximumFractionDigits:Math.max(d,6),useGrouping:false})};
 const number=(v,u='')=>dec(v)+(u?' '+u:'');
 const duration=(minutes)=>{if(!Number.isFinite(minutes)||minutes>1e13)throw Error('Duration is too large.');let sec=Math.round(minutes*60);return [Math.floor(sec/86400)?Math.floor(sec/86400)+'d':'',Math.floor(sec%86400/3600)?Math.floor(sec%86400/3600)+'h':'',Math.floor(sec%3600/60)+'m',sec%60+'s'].filter(Boolean).join(' ')};
 const pace=s=>{if(!Number.isFinite(s)||s>1e13)throw Error('Pace is too large.');let r=Math.round(s);return Math.floor(r/60)+':'+String(r%60).padStart(2,'0')};
 const m=(label,value)=>({label,value:String(value)});
 const result=(label,value,metrics,explanation,extra={})=>({label,value:String(value),metrics,explanation,...extra});
 const part=(label,value,color)=>({label,value,color});
 const bar=(...parts)=>parts.filter(x=>Number.isFinite(x.value)&&x.value>0);
 const rows=(headers,data,filename)=>({headers,data,filename});
 const work=(label,fields,calculate)=>({label,fields,calculate});
 const cfg=(intro,modes,opt={})=>({intro,modes,...opt});
 const amount=(mny,v,c)=>mny?money(v,c):number(v);
 const units=['item','g','kg','mL','L','cm','m'];
 const normalized=(q,unit)=>{let x={item:[1,'item'],g:[.001,'kg'],kg:[1,'kg'],mL:[.001,'L'],L:[1,'L'],cm:[.01,'m'],m:[1,'m']}[unit];return [q*x[0],x[1]]};
 const S={
 percentage:cfg('Calculate a portion, or change an amount by a percentage.',{
  part:work('Find a portion',[signed('pct','Percentage',15,{unit:'%'}),signed('value','Amount',250)],(v,c)=>{let x=v.value*v.pct/100;return result('Portion',number(x),[m('Original amount',number(v.value)),m('Remaining amount',number(v.value-x)),m('Decimal multiplier',number(v.pct/100))],'Amount × percentage ÷ 100.',{bars:v.value>0&&v.pct>=0&&v.pct<=100?bar(part('Portion',x),part('Remainder',v.value-x)):null})}),
  change:work('Add or subtract',[signed('value','Starting amount',250),signed('pct','Change',-15,{unit:'%'})],v=>{let x=v.value*v.pct/100;return result('New amount',number(v.value+x),[m('Change',number(x)),m('Original',number(v.value)),m('Multiplier',number(1+v.pct/100))],'Enter a negative percentage to reduce the amount.')})
 },{presets:{pct:[5,10,15,20,25,50]}}),
 percentage_change:cfg('Compare a previous value with a new one; see the direction and size of the change.',{
  compare:work('Compare values',[signed('old','Old value',120),signed('new','New value',150)],v=>{if(v.old===0)throw Error('The old value cannot be zero: percentage change is undefined.');let d=v.new-v.old,r=100*d/Math.abs(v.old);return result(r>0?'Increase':r<0?'Decrease':'No change',number(r,'%'),[m('Absolute change',number(d)),m('Old value',number(v.old)),m('New value',number(v.new)),m('New ÷ old',number(v.new/v.old))],'(New − old) ÷ absolute old × 100. A negative old value uses its magnitude so direction remains meaningful.')}),
  forecast:work('Apply change',[signed('old','Old value',120),signed('pct','Change',25,{unit:'%'})],v=>{let x=v.old+Math.abs(v.old)*v.pct/100;return result('New value',number(x),[m('Change',number(x-v.old)),m('Old value',number(v.old))],'Apply the change to the magnitude of the starting value.')})
 }),
 find_percentage:cfg('Turn a part and its total into a percentage and ratio.',{
  ratio:work('Part of total',[signed('part','Part',35),signed('total','Total',80)],v=>{if(v.total===0)throw Error('Total must not be zero.');let x=v.part/v.total;return result('Share of total',number(100*x,'%'),[m('Ratio',number(x)),m('Remaining',number(v.total-v.part)),m('Complement',number((1-x)*100,'%'))],'Part ÷ total × 100. Values outside 0–100% are allowed.',{bars:v.total>0&&v.part>=0&&v.part<=v.total?bar(part('Part',v.part),part('Remaining',v.total-v.part)):null})}),
  total:work('Find whole',[signed('part','Part',35),signed('pct','Known percentage',43.75,{unit:'%',exclusiveMin:false})],v=>{if(!v.pct)throw Error('Percentage cannot be zero.');let x=v.part/(v.pct/100);return result('Whole amount',number(x),[m('Part',number(v.part)),m('Percentage',number(v.pct,'%'))],'Divide the known part by its decimal percentage.')})
 }),
 discount:cfg('Compare shelf price with the real price after a single or stacked discount.',{
  single:work('Single discount',[cash('price','Regular price',500),p('pct','Discount',20),count('qty','Quantity',1,{default:1})],(v,c)=>discount(v,c,0)),
  stack:work('Stack discounts',[cash('price','Regular price',500),p('pct','First discount',20),p('second','Second discount',10),count('qty','Quantity',1,{default:1})],(v,c)=>discount(v,c,v.second))
 },{currency:true,presets:{pct:[5,10,15,20,25,50],second:[5,10,20]}}),
 vat:cfg('Calculate tax-inclusive totals from a price before VAT. Adjust the rate to your invoice.',{
  add:work('Add VAT',[cash('price','Net price per item',100),p('rate','VAT rate',15,{default:15,max:1000}),count('qty','Quantity',1,{default:1})],(v,c)=>vat(v,c,false))
 },{currency:true,presets:{rate:[0,5,10,15,20]}}),
 remove_vat:cfg('Separate a tax-inclusive price into net value and included VAT.',{
  remove:work('Extract VAT',[cash('price','Gross price per item',115),p('rate','VAT rate',15,{default:15,max:1000}),count('qty','Quantity',1,{default:1})],(v,c)=>vat(v,c,true))
 },{currency:true,presets:{rate:[0,5,10,15,20]}}),
 split_bill:cfg('Split a bill including tip, with currency-aware rounding that accounts for every person.',{
  equal:work('Split equally',[cash('bill','Bill subtotal',450),count('people','Number of people',3,{default:2,max:1000}),p('tip','Tip',10,{default:10,max:1000})],(v,c)=>{let f=minorFactor(c),subtotal=Math.round(v.bill*f),tip=Math.round(subtotal*v.tip/100),total=subtotal+tip,base=Math.floor(total/v.people),extra=total%v.people;return result('Approx. per person',money(total/f/v.people,c),[m('Bill',money(subtotal/f,c)),m('Tip',money(tip/f,c)),m('Total to pay',money(total/f,c)),m('Exact split',extra?extra+' × '+money((base+1)/f,c)+'; '+(v.people-extra)+' × '+money(base/f,c):v.people+' × '+money(base/f,c))],'Tip and shares are rounded to the currency’s smallest unit. Leftover units are allocated so all shares add up to the total.',{bars:bar(part('Bill',subtotal),part('Tip',tip))})}),
  fixed:work('Fixed tip amount',[cash('bill','Bill subtotal',450),count('people','Number of people',3,{default:2,max:1000}),cash('tip','Tip amount',45)],(v,c)=>{let f=minorFactor(c),total=Math.round(v.bill*f)+Math.round(v.tip*f),base=Math.floor(total/v.people),extra=total%v.people;return result('Approx. per person',money(total/f/v.people,c),[m('Tip',money(v.tip,c)),m('Total',money(total/f,c)),m('Exact split',extra?extra+' × '+money((base+1)/f,c)+'; '+(v.people-extra)+' × '+money(base/f,c):v.people+' × '+money(base/f,c))],'Shares are allocated to the currency’s smallest unit.',{bars:bar(part('Bill',v.bill),part('Tip',v.tip))})})
 },{currency:true,presets:{tip:[0,5,10,15,20]}}),
 unit_price:cfg('Normalize pack prices into a meaningful cost per item, kilogram, litre or metre.',{
  unit:work('Price per unit',[cash('price','Pack price',50),positive('qty','Quantity in pack',500),sel('unit','Quantity unit','g',units,{default:'item'})],(v,c)=>{let [q,u]=normalized(v.qty,v.unit),x=v.price/q;return result('Cost per '+u,unitMoney(x,c),[m('Pack price',money(v.price,c)),m('Pack quantity',number(q,u)),m('Entered unit cost',unitMoney(v.price/v.qty,c)+' / '+v.unit)],'Uses a common unit so different pack sizes are comparable.')})
 },{currency:true}),
 compare_prices:cfg('Compare two packs fairly, even if one is in grams and the other in kilograms.',{
  compare:work('Compare packs',[cash('a','Price',40,{group:'Pack A'}),positive('qa','Quantity',500,{group:'Pack A'}),sel('ua','Quantity unit','g',units,{default:'item',group:'Pack A'}),cash('b','Price',70,{group:'Pack B'}),positive('qb','Quantity',1,{group:'Pack B'}),sel('ub','Quantity unit','kg',units,{default:'item',group:'Pack B'})],(v,c)=>{let [qa,u]=normalized(v.qa,v.ua),[qb,w]=normalized(v.qb,v.ub);if(u!==w)throw Error('Choose compatible measurement units for both packs.');let a=v.a/qa,b=v.b/qb,d=Math.abs(a-b),cheap=Math.min(a,b),dear=Math.max(a,b);return result(d<=1e-9?'Equal unit price':a<b?'Pack A is cheaper':'Pack B is cheaper',unitMoney(cheap,c)+' / '+u,[m('Pack A per '+u,unitMoney(a,c)),m('Pack B per '+u,unitMoney(b,c)),m('Saving per '+u,unitMoney(d,c)),m('Relative saving',number(dear?d/dear*100:0,'%'))],'Compare common-unit prices, not pack prices alone.',{bars:bar(part('Pack A unit cost',a),part('Pack B unit cost',b))})})
 },{currency:true}),
 overtime_pay:cfg('Estimate gross overtime pay and separate the ordinary portion from the premium.',{
  hours:work('Overtime hours',[cash('rate','Ordinary hourly rate',100),n('hours','Overtime hours',8,{max:10000,unit:'h'}),n('mult','Pay multiplier',1.5,{default:1.5,max:10,exclusiveMin:true})],(v,c)=>{let base=v.rate*v.hours,paid=base*v.mult;return result('Gross overtime pay',money(paid,c),[m('Ordinary-value portion',money(base,c)),m('Premium above base',money(paid-base,c)),m('Overtime rate per hour',money(v.rate*v.mult,c))],'Hourly rate × hours × multiplier. Gross estimate; excludes deductions, taxes and employer-specific rules.',{bars:paid>=base?bar(part('Base',base),part('Premium',paid-base)):null})})
 },{currency:true,presets:{mult:[1,1.25,1.5,2]}}),
 shift_allowance:cfg('Calculate a percentage-based shift allowance, separately from ordinary pay.',{
  percent:work('Percentage allowance',[cash('rate','Hourly rate',100),n('hours','Eligible hours per shift',8,{max:24,unit:'h'}),p('pct','Allowance rate',23,{max:1000}),count('shifts','Number of shifts',5,{default:1,max:366})],(v,c)=>{let base=v.rate*v.hours*v.shifts,a=base*v.pct/100;return result('Total gross allowance',money(a,c),[m('Allowance per shift',money(a/v.shifts,c)),m('Ordinary pay',money(base,c)),m('Including ordinary pay',money(base+a,c)),m('Eligible hours',number(v.hours*v.shifts,'h'))],'If your agreement calculates allowances differently, adjust the eligible hours and rate.',{bars:bar(part('Ordinary pay',base),part('Allowance',a))})}),
  fixed:work('Fixed allowance',[cash('fixed','Allowance per shift',50),count('shifts','Eligible shifts',5,{max:366})],(v,c)=>result('Total allowance',money(v.fixed*v.shifts,c),[m('Per shift',money(v.fixed,c)),m('Shifts',number(v.shifts))],'Gross estimate before deductions.'))
 },{currency:true}),
 monthly_budget:cfg('Plan how money is allocated each month and distinguish surplus from shortfall.',{
  summary:work('Quick budget',[cash('income','Monthly take-home income',12000),cash('fixed','Fixed costs',5000),cash('other','Other spending',3000),cash('savings','Planned savings',500,{default:0})],(v,c)=>budget(v.income,[['Fixed costs',v.fixed],['Other spending',v.other],['Savings',v.savings]],c)),
  detailed:work('Itemized budget',[cash('income','Monthly take-home income',12000),cash('home','Housing & utilities',4200,{default:0}),cash('food','Food & groceries',1700,{default:0}),cash('transport','Transport & fuel',1500,{default:0}),cash('debt','Debt repayments',500,{default:0}),cash('insurance','Insurance & health',400,{default:0}),cash('other','Other spending',700,{default:0}),cash('savings','Savings allocation',500,{default:0})],(v,c)=>budget(v.income,[['Housing & utilities',v.home],['Food & groceries',v.food],['Transport & fuel',v.transport],['Debt repayments',v.debt],['Insurance & health',v.insurance],['Other spending',v.other],['Savings',v.savings]],c))
 },{currency:true}),
 savings_goal:cfg('Plan a target with fixed contributions; see the gap and when it can be closed.',{
  time:work('Time to goal',[cash('goal','Target amount',5000),cash('saved','Already saved',1500),cash('monthly','Monthly savings',500)],(v,c)=>{let gap=Math.max(0,v.goal-v.saved);if(gap>0&&v.monthly===0)throw Error('Enter a positive monthly contribution to close the gap.');let months=gap?Math.ceil(gap/v.monthly):0;return savings(v.goal,v.saved,gap,months,v.monthly,c)}),
  required:work('Required contribution',[cash('goal','Target amount',5000),cash('saved','Already saved',1500),count('months','Target months',7,{max:1200})],(v,c)=>{let gap=Math.max(0,v.goal-v.saved),f=minorFactor(c),monthly=Math.ceil(gap*f/v.months-1e-8)/f;let r=savings(v.goal,v.saved,gap,v.months,monthly,c);r.label='Monthly contribution needed';r.value=money(monthly,c);return r})
 },{currency:true}),
 compound_growth:cfg('Explore compound growth, with optional regular additions, not a guaranteed investment return.',{
  annual:work('One-time amount',[cash('initial','Starting amount',1000),signed('rate','Annual rate',10,{min:-100,max:1000,unit:'%'}),count('years','Years',5,{max:100})],(v,c)=>growth(v,c,0,1)),
  recurring:work('Regular contributions',[cash('initial','Starting amount',1000),signed('rate','Annual nominal rate',10,{min:-100,max:1000,unit:'%'}),count('years','Years',5,{max:100}),cash('monthly','Monthly contribution',100)],(v,c)=>growth(v,c,v.monthly,12))
 },{currency:true}),
 simple_interest:cfg('Calculate non-compounded interest for a chosen term.',{
  years:work('By years',[cash('principal','Principal',1000),signed('rate','Annual rate',10,{min:-100,max:1000,unit:'%'}),n('years','Term in years',3,{max:100,unit:'yr'})],(v,c)=>simple(v,v.years,c)),
  days:work('By days (365-day basis)',[cash('principal','Principal',1000),signed('rate','Annual rate',10,{min:-100,max:1000,unit:'%'}),count('days','Days',180,{max:36500})],(v,c)=>simple(v,v.days/365,c))
 },{currency:true}),
 loan_payment:cfg('Estimate regular repayments and review principal and interest month by month.',{
  repayment:work('Monthly instalment',[cash('principal','Loan amount',12000),p('rate','Annual nominal interest',10,{max:1000}),count('months','Loan term in months',12,{max:600}),cash('extra','Extra monthly repayment',0,{default:0})],(v,c)=>loan(v,c))
 },{currency:true}),
 profit_margin:cfg('Determine gross profit and the percentage of revenue retained after cost.',{
  actual:work('Actual margin',[cash('cost','Cost per item',80),positive('price','Selling price',100,{money:true})],(v,c)=>{let profit=v.price-v.cost;return result('Gross margin',number(100*profit/v.price,'%'),[m('Gross profit per item',money(profit,c)),m('Cost',money(v.cost,c)),m('Selling price',money(v.price,c)),m('Markup on cost',v.cost?number(100*profit/v.cost,'%'):'Undefined at zero cost')],'Margin is profit ÷ selling price, not profit ÷ cost. Excludes overhead and taxes.',{bars:profit>=0?bar(part('Cost',v.cost),part('Profit',profit)):null})}),
  target:work('Target margin',[cash('cost','Cost per item',80),signed('margin','Target margin',20,{min:-1000,max:100,unit:'%'})],(v,c)=>{if(v.margin>=100)throw Error('Target must be below 100%.');if(!v.cost)throw Error('Enter a positive cost for this pricing calculation.');let price=v.cost/(1-v.margin/100);return result('Target selling price',money(price,c),[m('Gross profit',money(price-v.cost,c)),m('Target margin',number(v.margin,'%'))],'Cost ÷ (1 − target margin). Round up if needed to protect the target margin.')})
 },{currency:true}),
 markup:cfg('Work out a selling price using markup on cost, or derive the markup from existing prices.',{
  price:work('Set selling price',[cash('cost','Cost per item',80),signed('pct','Markup',25,{min:-100,max:1000,unit:'%'})],(v,c)=>markup(v.cost,v.cost*(1+v.pct/100),c)),
  derive:work('Find markup',[positive('cost','Cost per item',80,{money:true}),cash('price','Selling price',100)],(v,c)=>{let r=markup(v.cost,v.price,c);r.label='Markup on cost';r.value=number(100*(v.price-v.cost)/v.cost,'%');return r})
 },{currency:true}),
 break_even:cfg('Find the sales required to recover fixed costs, optionally with a target profit.',{
  units:work('Required sales',[cash('fixed','Fixed costs',500),cash('price','Selling price per unit',25),cash('variable','Variable cost per unit',15),cash('target','Additional target profit',0,{default:0})],(v,c)=>breakeven(v,c))
 },{currency:true}),
 exchange_rate:cfg('Convert using a rate you enter from your bank or provider. No live exchange rate is implied.',{
  rate:work('Direct rate',[n('amount','Amount to convert',1000),positive('rate','Target units for 1 source unit',0.055),sel('source','Source currency','ZAR',currencies),sel('target','Target currency','USD',currencies),p('fee','Percentage fee',0,{default:0})],(v,c)=>exchange(v,v.rate)),
  reverse:work('Inverse rate',[n('amount','Amount to convert',100),positive('rate','Source units for 1 target unit',0.055),sel('source','Source currency','USD',currencies),sel('target','Target currency','ZAR',currencies),p('fee','Percentage fee',0,{default:0})],(v,c)=>exchange(v,1/v.rate))
 }),
 fuel_cost:cfg('Plan the fuel volume and cost of a journey, multiple trips or a return journey.',{
  trip:work('Trip estimate',[n('distance','One-way distance',120,{unit:'km'}),n('consumption','Fuel use',7,{unit:'L/100 km'}),cash('price','Fuel price per litre',22),count('trips','Number of journeys',1,{default:1}),sel('direction','Journey type','One way',['One way','Return trip'])],(v,c)=>fuel(v,c)),
  economy:work('Measured economy',[n('distance','Distance travelled',120,{unit:'km',exclusiveMin:true}),n('litres','Litres used',8,{unit:'L'})],v=>result('Fuel consumption',number(100*v.litres/v.distance,'L/100 km'),[m('Distance',number(v.distance,'km')),m('Fuel used',number(v.litres,'L')),m('Economy',v.litres?number(v.distance/v.litres,'km/L'):'Not finite at zero fuel')],'Best measured using actual distance and refill volume.'))
 },{currency:true}),
 trip_time:cfg('Calculate a driving time and add stops or delays. Plan an arrival time without claiming live traffic.',{
  plan:work('Journey plan',[n('distance','Distance',120,{unit:'km'}),positive('speed','Average moving speed',80,{unit:'km/h'}),n('stops','Stops & delays',10,{default:0,unit:'min'}),{id:'departure',label:'Optional departure (local clock)',type:'time',example:'08:00',default:''}],v=>{let moving=v.distance/v.speed*60,total=moving+v.stops,metrics=[m('Moving time',duration(moving)),m('Stops & delays',duration(v.stops)),m('Overall average',total?number(v.distance/total*60,'km/h'):'—')];if(v.departure){let [h,min]=v.departure.split(':').map(Number),x=Math.round(h*60+min+total),days=Math.floor(x/1440);metrics.push(m('Estimated arrival',String(Math.floor(x%1440/60)).padStart(2,'0')+':'+String(x%60).padStart(2,'0')+(days?' (+'+days+' day'+(days===1?'':'s')+')':'')))}return result('Estimated journey time',duration(total),metrics,'Constant-average estimate, not navigation, live traffic or a safe-speed recommendation.',{bars:bar(part('Moving',moving),part('Stopped',v.stops))})})
 }),
 average_speed:cfg('Calculate speed from measured distance and time, including a separate stopped-time estimate.',{
  average:work('One journey',[n('distance','Distance',120,{unit:'km'}),positive('minutes','Moving duration',90,{unit:'min'}),n('stops','Stopped time',15,{default:0,unit:'min'})],v=>speed(v.distance,v.minutes,v.stops)),
  two:work('Two journeys',[n('a','Leg A distance',60,{unit:'km'}),positive('ta','Leg A time',60,{unit:'min'}),n('b','Leg B distance',60,{unit:'km'}),positive('tb','Leg B time',30,{unit:'min'})],v=>speed(v.a+v.b,v.ta+v.tb,0))
 }),
 running_pace:cfg('Work out pace per kilometre and mile, or estimate finish times for a chosen pace.',{
  measured:work('From a run',[positive('distance','Run distance',5,{unit:'km'}),n('minutes','Whole minutes',30,{integer:true,step:1}),n('seconds','Additional seconds',0,{default:0,max:59,integer:true,step:1})],v=>{const s=v.minutes*60+v.seconds;if(s<=0)throw Error('Run duration must be positive.');return run(v.distance,s/v.distance)}),
  target:work('Target pace',[positive('distance','Target distance',10,{unit:'km'}),n('minutes','Minutes per km',5,{integer:true,step:1}),n('seconds','Seconds per km',30,{default:0,max:59,integer:true,step:1})],v=>{let x=v.minutes*60+v.seconds;if(!x)throw Error('Pace must be positive.');let r=run(v.distance,x);r.label='Target finish time';r.value=duration(v.distance*x/60);return r})
 }),
 download_time:cfg('Estimate the time to transfer a file using a line speed and realistic efficiency.',{
  estimate:work('Transfer time',[n('size','File size',1000),positive('speed','Connection speed',20,{unit:'Mbps'}),sel('unit','File size unit','MB',['MB','GB','MiB','GiB']),p('eff','Effective throughput',85,{default:100,exclusiveMin:true})],v=>{let bytes=v.size*{MB:1e6,GB:1e9,MiB:1048576,GiB:1073741824}[v.unit],ideal=bytes*8/v.speed/1e6,actual=ideal/(v.eff/100);return result('Estimated transfer time',duration(actual/60),[m('Ideal time',duration(ideal/60)),m('Effective speed',number(v.speed*v.eff/100,'Mbps')),m('Effective rate',number(v.speed*v.eff/800,'MB/s'))],'Uses bits per second for transfer speed. Actual throughput can vary; efficiency accounts for overhead.')})
 }),
 electricity_cost:cfg('Estimate energy usage and running cost for one or more devices.',{
  cost:work('Running cost',[n('watts','Rated power',1000,{unit:'W'}),n('hours','Active hours per day',2,{max:24,unit:'h'}),count('days','Billing days',30,{default:30,max:366}),cash('tariff','Cost per kWh',3),count('count','Identical devices',1,{default:1,max:10000})],(v,c)=>{let per=v.watts*v.hours*v.count/1000,kwh=per*v.days;return result('Period energy cost',money(kwh*v.tariff,c),[m('Energy per day',number(per,'kWh')),m('Total energy',number(kwh,'kWh')),m('Daily cost',money(per*v.tariff,c)),m('Cost per active hour',money(v.watts*v.count/1000*v.tariff,c))],'Assumes constant rated power during active hours, excluding fixed charges, variable tariffs and standby consumption.')}),
  compare:work('Compare devices',[n('a','Device A power',1000,{unit:'W'}),n('b','Device B power',750,{unit:'W'}),n('hours','Hours per day',2,{max:24,unit:'h'}),count('days','Billing days',30,{default:30,max:366}),cash('tariff','Cost per kWh',3)],(v,c)=>{let a=v.a*v.hours*v.days/1000*v.tariff,b=v.b*v.hours*v.days/1000*v.tariff;return result('Energy cost difference',money(Math.abs(a-b),c),[m('Device A',money(a,c)),m('Device B',money(b,c)),m('Cheaper to run',a===b?'Equal':a<b?'Device A':'Device B')],'Same run time and energy tariff for both devices.',{bars:bar(part('Device A',a),part('Device B',b))})})
 },{currency:true}),
 battery_runtime:cfg('Estimate runtime from usable battery energy and a constant power draw.',{
  wh:work('Battery rated in Wh',[n('wh','Battery capacity',60,{unit:'Wh'}),positive('load','Power draw',12,{unit:'W'}),p('eff','Usable energy / efficiency',85,{default:85,exclusiveMin:true})],v=>runtime(v.wh,v.load,v.eff)),
  mah:work('Battery rated in mAh',[n('mah','Rated capacity',10000,{unit:'mAh'}),positive('volts','Nominal voltage',3.7,{unit:'V'}),positive('load','Power draw',12,{unit:'W'}),p('eff','Usable energy / efficiency',85,{default:85,exclusiveMin:true})],v=>runtime(v.mah*v.volts/1000,v.load,v.eff))
 }),
 battery_energy:cfg('Convert battery capacity using its nominal voltage; distinguish mAh from stored energy.',{
  mah:work('mAh to energy',[n('mah','Capacity',5000,{unit:'mAh'}),positive('volts','Nominal voltage',3.7,{unit:'V'})],v=>battery(v.mah*v.volts/1000,v.volts,false)),
  wh:work('Energy to mAh',[n('wh','Battery energy',18.5,{unit:'Wh'}),positive('volts','Nominal voltage',3.7,{unit:'V'})],v=>battery(v.wh,v.volts,true))
 }),
 dc_power:cfg('Solve the DC power relationship P = V × I. Choose which value is unknown.',{
  power:work('Find power',[n('volts','Voltage',12,{unit:'V'}),n('amps','Current',2,{unit:'A'})],v=>power(v.volts,v.amps,'power')),
  current:work('Find current',[n('watts','Power',24,{unit:'W'}),positive('volts','Voltage',12,{unit:'V'})],v=>power(v.volts,v.watts/v.volts,'current')),
  voltage:work('Find voltage',[n('watts','Power',24,{unit:'W'}),positive('amps','Current',2,{unit:'A'})],v=>power(v.watts/v.amps,v.amps,'voltage'))
 }),
 ohms_law:cfg('Solve voltage, current, resistance and dissipated power for an ideal DC resistor.',{
  vr:work('Voltage + resistance',[n('volts','Voltage',12,{unit:'V'}),positive('ohms','Resistance',6,{unit:'Ω'})],v=>ohm(v.volts,v.volts/v.ohms,v.ohms,'Current')),
  vi:work('Voltage + current',[n('volts','Voltage',12,{unit:'V'}),positive('amps','Current',2,{unit:'A'})],v=>ohm(v.volts,v.amps,v.volts/v.amps,'Resistance')),
  ir:work('Current + resistance',[n('amps','Current',2,{unit:'A'}),n('ohms','Resistance',6,{unit:'Ω'})],v=>ohm(v.amps*v.ohms,v.amps,v.ohms,'Voltage'))
 }),
 parallel_resistance:cfg('Calculate equivalent parallel resistance; add up to four branches or identical resistors.',{
  branches:work('Individual branches',[n('r1','Resistance 1',10,{unit:'Ω'}),n('r2','Resistance 2',10,{unit:'Ω'}),n('r3','Optional resistance 3',20,{unit:'Ω',optional:true}),n('r4','Optional resistance 4',30,{unit:'Ω',optional:true})],v=>parallel([v.r1,v.r2,v.r3,v.r4].filter(x=>x!=null))),
  equal:work('Identical resistors',[n('r','Resistance of each',100,{unit:'Ω'}),count('count','Number of parallel branches',4,{max:1000})],v=>parallel(Array(v.count).fill(v.r)))
 })
 };
 function discount(v,c,s){let regular=v.price*v.qty,paid=regular*(1-v.pct/100)*(1-s/100),save=regular-paid;return result('Final price',money(paid,c),[m('Total discount',money(save,c)),m('Regular total',money(regular,c)),m('Final per item',money(paid/v.qty,c)),m('Effective discount',number(regular?100*save/regular:100*(1-(1-v.pct/100)*(1-s/100)),'%'))],s?'Stacked discounts apply sequentially, not additively.':'Discount applies to every item.',{bars:bar(part('Pay',paid),part('Save',save))})}
 function vat(v,c,remove){let original=v.price*v.qty,net=remove?original/(1+v.rate/100):original,gross=remove?original:net*(1+v.rate/100),tax=gross-net;return result(remove?'Net before VAT':'Gross including VAT',money(remove?net:gross,c),[m('Net total',money(net,c)),m('VAT total',money(tax,c)),m('Gross total',money(gross,c)),m('Gross per item',money(gross/v.qty,c))],remove?'Gross ÷ (1 + rate ÷ 100) separates included VAT.':'Net × rate ÷ 100. Actual line-item tax rounding may differ.',{bars:bar(part('Net',net),part('VAT',tax))})}
 function budget(income,items,c){let spend=items.reduce((a,[,x])=>a+x,0),remain=income-spend;return result(remain>=0?'Money remaining':'Budget shortfall',money(remain,c),[m('Monthly income',money(income,c)),m('Total allocated',money(spend,c)),m('Income allocated',income?number(100*spend/income,'%'):'Not defined without income')],'Enter non-overlapping categories. Savings are a planned allocation, not an expense.',{bars:bar(...items.map(([l,v])=>part(l,v)),part('Unallocated',Math.max(0,remain))),table:rows(['Category','Amount'],[...items.map(([l,v])=>[l,money(v,c)]),['Unallocated / shortfall',money(remain,c)]],'monthly-budget.csv')})}
 function savings(goal,saved,gap,months,monthly,c){let projected=saved+monthly*months;return result('Time to target',number(months,months===1?'month':'months'),[m('Still needed',money(gap,c)),m('Monthly saving',money(monthly,c)),m('Projected balance',money(projected,c)),m('Goal completed',number(goal?Math.min(saved/goal*100,100):100,'%'))],'Assumes constant contributions, no interest, no fees, and no withdrawals.',{bars:bar(part('Already saved',Math.min(goal,saved)),part('To save',gap))})}
 function growth(v,c,deposit,freq){let balance=v.initial,total=v.initial,r=v.rate/100/freq,table=[];for(let y=1;y<=v.years;y++){for(let i=0;i<freq;i++){balance=balance*(1+r)+deposit;total+=deposit}if(!Number.isFinite(balance))throw Error('Result too large.');table.push([String(y),money(total,c),money(balance,c),money(balance-total,c)])}return result('Future balance estimate',money(balance,c),[m('Total contributions',money(total,c)),m('Growth / loss',money(balance-total,c)),m('Term',number(v.years,'years'))],freq===1?'Annual compounding with no additional contributions; excludes tax and fees.':'Nominal annual rate compounded monthly, with deposits at each month-end; excludes tax and fees.',{bars:balance>=total?bar(part('Contributions',total),part('Growth',balance-total)):null,table:rows(['Year','Contributed','Balance','Growth'],table,'compound-growth.csv')})}
 function simple(v,year,c){let interest=v.principal*v.rate/100*year,total=v.principal+interest;return result('Simple interest',money(interest,c),[m('Principal',money(v.principal,c)),m('Total amount',money(total,c)),m('Term',number(year,'years'))],'Principal × annual rate × years. Interest does not compound. Excludes fees.',{bars:interest>=0?bar(part('Principal',v.principal),part('Interest',interest)):null})}
 function loan(v,c){const r=v.rate/1200,b=v.principal,n=v.months,pay=r===0?b/n:b*r/(-Math.expm1(-n*Math.log1p(r)));let bal=b,total=0,interest=0,table=[],month=0,extra=v.extra;while(bal>1e-8&&month<n){let i=bal*r,payment=Math.min(bal+i,pay+extra),principal=payment-i;if(principal<=0)throw Error('Payment cannot reduce the principal.');if(month===n-1){payment=bal+i;principal=bal}bal=Math.max(0,bal-principal);total+=payment;interest+=i;table.push([String(++month),money(payment,c),money(principal,c),money(i,c),money(bal,c)])}let baseline=Math.max(0,pay*n-b);return result('Regular monthly instalment',money(pay,c),[m('Planned monthly payment',money(pay+extra,c)),m('Total estimated repayment',money(total,c)),m('Total estimated interest',money(interest,c)),m('Payoff time',number(month,'months')),m('Months saved',number(n-month)),m('Interest saved',money(Math.max(0,baseline-interest),c))],'Fixed nominal rate; monthly amortization. Excludes fees, insurance and lender-specific rounding. Extra paid each month reduces principal.',{bars:bar(part('Principal',b),part('Interest',interest)),table:rows(['Month','Payment','Principal','Interest','Balance'],table,'loan-amortization.csv')})}
 function markup(cost,price,c){let p=price-cost;return result('Selling price',money(price,c),[m('Gross profit',money(p,c)),m('Markup on cost',cost?number(p/cost*100,'%'):'Undefined at zero cost'),m('Gross margin',price?number(p/price*100,'%'):'Undefined at zero sales')],'Markup is applied to cost; gross margin is measured against selling price.',{bars:p>=0?bar(part('Cost',cost),part('Profit',p)):null})}
 function breakeven(v,c){let contribution=v.price-v.variable;if(contribution<=0&&v.fixed+v.target>0)throw Error('Selling price must exceed variable cost to recover fixed costs or profit.');if(contribution<0)throw Error('Each sale creates a loss.');let units=v.fixed+v.target?Math.ceil((v.fixed+v.target)/contribution):0,revenue=units*v.price,cost=v.fixed+units*v.variable;return result('Whole units needed',number(units,'units'),[m('Contribution per unit',money(contribution,c)),m('Sales revenue',money(revenue,c)),m('Total cost',money(cost,c)),m('Projected operating profit',money(revenue-cost,c))],'Rounds upward to whole sales; excludes taxes, financing and other unentered costs.',{bars:bar(part('Fixed costs',v.fixed),part('Variable costs',units*v.variable),part('Profit',Math.max(0,revenue-cost)))})}
 function exchange(v,rate){if(v.source===v.target&&Math.abs(rate-1)>1e-9)throw Error('The same source and target currency must have a rate of 1.');let gross=v.amount*rate,fee=gross*v.fee/100;return result('Converted amount after fee',money(gross-fee,v.target),[m('Source amount',money(v.amount,v.source)),m('Before fee',money(gross,v.target)),m('Estimated fee',money(fee,v.target)),m('1 '+v.source+' in '+v.target,number(rate)),m('1 '+v.target+' in '+v.source,number(1/rate))],'Uses your manually entered rate. Check the provider’s actual quote, spreads, fees and conversion terms.')}
 function fuel(v,c){let d=v.distance*v.trips*(v.direction==='Return trip'?2:1),l=d*v.consumption/100;return result('Estimated total fuel cost',money(l*v.price,c),[m('Combined distance',number(d,'km')),m('Fuel needed',number(l,'L')),m('Cost per km',money(v.consumption*v.price/100,c)),m('Fuel use',number(v.consumption,'L/100 km'))],'Assumes the entered consumption and price; real consumption varies with conditions.')}
 function speed(d,t,s){let moving=d*60/t,overall=d*60/(t+s);return result('Average moving speed',number(moving,'km/h'),[m('Moving speed',number(moving/1.609344,'mph')),m('Overall average',number(overall,'km/h')),m('Distance',number(d,'km')),m('Total time',duration(t+s))],'Average speed is total distance divided by total elapsed time, not the arithmetic mean of two speeds.')}
 function run(d,s){return result('Average pace',pace(s)+' /km',[m('Pace per mile',pace(s*1.609344)+' /mi'),m('Average speed',number(3600/s,'km/h')),m('Finish time',duration(d*s/60)),m('At same pace: 5 km',duration(5*s/60)),m('At same pace: 10 km',duration(10*s/60)),m('At same pace: 21.1 km',duration(21.1*s/60))],'Finish-time comparisons assume the same pace throughout; they are not performance predictions.')}
 function runtime(wh,load,eff){let usable=wh*eff/100,hours=usable/load;return result('Estimated runtime',duration(hours*60),[m('Rated energy',number(wh,'Wh')),m('Usable energy',number(usable,'Wh')),m('Runtime in hours',number(hours,'h')),m('Constant load',number(load,'W'))],'Estimate only; battery age, cutoff voltage, temperature and changing load affect actual runtime.',{bars:bar(part('Usable',usable),part('Unavailable',wh-usable))})}
 function battery(wh,volts,reverse){let mah=wh*1000/volts;return result(reverse?'Equivalent capacity':'Stored energy',reverse?number(mah,'mAh'):number(wh,'Wh'),[m('Capacity',number(mah,'mAh')),m('Energy',number(wh/1000,'kWh')),m('Energy',number(wh*3600,'J')),m('Nominal voltage',number(volts,'V'))],'Wh = mAh × nominal voltage ÷ 1,000. This is a nominal energy estimate, not a battery condition test.')}
 function power(v,a,which){let w=v*a;return result({power:'DC power',current:'DC current',voltage:'DC voltage'}[which],which==='power'?number(w,'W'):which==='current'?number(a,'A'):number(v,'V'),[m('Voltage',number(v,'V')),m('Current',number(a,'A')),m('Power',number(w,'W')),m('Energy in one hour',number(w,'Wh'))],'For steady DC only. AC and real loads can require other factors; do not use this as an electrical safety rating.')}
 function ohm(v,a,r,which){let w=v*a;return result(which,which==='Voltage'?number(v,'V'):which==='Current'?number(a,'A'):number(r,'Ω'),[m('Voltage',number(v,'V')),m('Current',number(a,'A')),m('Resistance',number(r,'Ω')),m('Dissipated power',number(w,'W'))],'Ideal linear DC resistor. Actual heat, tolerances, current limits and component ratings must be assessed separately.')}
 function parallel(rs){let min=Math.min(...rs),eq=min===0?0:min/rs.reduce((a,r)=>a+min/r,0),series=rs.reduce((a,b)=>a+b,0);return result('Equivalent resistance',number(eq,'Ω'),[m('Branches',number(rs.length)),m('Smallest branch',number(Math.min(...rs),'Ω')),m('Same resistors in series',number(series,'Ω'))],rs.includes(0)?'A zero-ohm branch shorts the ideal parallel network.':'Reciprocal of the sum of branch conductances. Ideal resistor network only.')}
 function validate(mode,values){const out={};for(const f of mode.fields){let val=values[f.id];if(f.type==='select'){if(!f.options.includes(val))throw Error('Choose a valid '+f.label.toLowerCase()+'.');out[f.id]=val;continue}if(f.type==='time'){if(val&&!/^([01]\d|2[0-3]):[0-5]\d$/.test(val))throw Error('Choose a valid time.');out[f.id]=val||'';continue}if(val===''||val===null||val===undefined){if(f.optional){out[f.id]=null;continue}return null}let x=Number(val);if(!Number.isFinite(x)||x<f.min||f.exclusiveMin&&x<=f.min||x>f.max||f.integer&&!Number.isInteger(x))throw Error(f.label+': '+(f.integer?'enter a whole number; ':'')+(f.exclusiveMin?'greater than ':'at least ')+f.min+' and at most '+f.max+'.');out[f.id]=x;}return out}
 function calculate(id,key,values,currency='ZAR'){const config=S[id],mode=config?.modes[key];if(!mode)throw Error('Unknown calculator mode.');const valid=validate(mode,values);return valid?mode.calculate(valid,currencies.includes(currency)?currency:'ZAR'):null}
 return {schema:S,calculate,validate,currencies};
})();
if(typeof module!=='undefined')module.exports=Everyday;

/* Keeps the normal Toolbox navigation, favourite control and result copy
   actions, while the workbench itself is purpose-specific. */
function everydayTool(t){
 const config=Everyday.schema[t.id],area=$('body'),key='everyday.v1.'+t.id;
 let stored={},history=[],cur='ZAR',mode=Object.keys(config.modes)[0],last=null;
 function read(k,fallback){try{return JSON.parse(localStorage.getItem(k)||'null')??fallback}catch{return fallback}}
 function persist(k,v){try{localStorage.setItem(k,JSON.stringify(v));return true}catch{return false}}
 const allowed=Object.keys(config.modes);
 stored=read(key+'.draft',{});if(!stored||typeof stored!=='object'||Array.isArray(stored))stored={};
 history=read(key+'.history',[]);if(!Array.isArray(history))history=[];
 history=history.filter(x=>x&&allowed.includes(x.mode)&&x.values&&typeof x.values==='object'&&typeof x.title==='string').slice(0,20);
 const lastCurrency=read('everyday.currency','ZAR');cur=Everyday.currencies.includes(lastCurrency)?lastCurrency:'ZAR';
 if(allowed.includes(stored.mode))mode=stored.mode;
 if(Everyday.currencies.includes(stored.currency))cur=stored.currency;
 let drafts=stored.drafts&&typeof stored.drafts==='object'?stored.drafts:{};
 const el=(tag,cls,text)=>{let e=document.createElement(tag);if(cls)e.className=cls;if(text!==undefined)e.textContent=text;return e};
 function makeBtn(label,fn,cls=''){let b=el('button',cls,label);b.type='button';b.onclick=fn;return b}
 const desc=el('p','ed-intro',config.intro),shell=el('div','ed-app'),toolbar=el('div','ed-switches'),form=el('div','ed-fields'),presets=el('div','ed-preset-panel'),formActions=el('div','ed-actions'),stateText=el('p','ed-state'),extras=el('div','ed-extras'),historyBox=el('details','ed-history');
 stateText.setAttribute('role','status');area.replaceChildren(desc,shell);
 shell.append(toolbar,form,presets,formActions,stateText);
 const resultSection=$('answer').closest('section');resultSection.classList.add('ed-result');
 // Preserve shared answer/detail and Copy result controls.
 resultSection.after(extras,historyBox);
 const historySummary=el('summary','','Saved calculations'),historyList=el('div','ed-history-list');
 historyBox.append(historySummary,historyList);
 let modeSelect=null;
 if(allowed.length>1){
  let lbl=el('label','ed-choice','Calculation mode');modeSelect=el('select');modeSelect.id='ed-mode';
  for(const k of allowed){const o=el('option','',config.modes[k].label);o.value=k;modeSelect.append(o)}modeSelect.value=mode;
  modeSelect.onchange=()=>{capture();mode=modeSelect.value;buildFields();update()};
  lbl.append(modeSelect);toolbar.append(lbl);
 }
 let currencySelect=null;
 if(config.currency){
  let lbl=el('label','ed-choice','Currency display');currencySelect=el('select');currencySelect.id='ed-currency';
  for(const c of Everyday.currencies){let o=el('option','',c);o.value=c;currencySelect.append(o)}currencySelect.value=cur;
  currencySelect.onchange=()=>{cur=currencySelect.value;persist('everyday.currency',cur);for(const icon of form.querySelectorAll('[data-money-unit]'))icon.textContent=cur;update()};lbl.append(currencySelect);toolbar.append(lbl)
 }
 if(!toolbar.children.length)toolbar.hidden=true;
 const exampleBtn=makeBtn('Try an example',()=>{let m=config.modes[mode];for(const f of m.fields)input(f).value=String(f.example??'');update();resultSection.scrollIntoView({block:'nearest',behavior:'auto'})}),
 clearBtn=makeBtn('Clear inputs',()=>{drafts[mode]={};buildFields();update()});
 const resultBtn=makeBtn('View calculation ↓',()=>resultSection.scrollIntoView({block:'start',behavior:'auto'}),'ed-jump');
 formActions.append(exampleBtn,clearBtn,resultBtn);
 const saveBtn=makeBtn('Save calculation',()=>{
  if(!last)return;
  const values=capture(),entry={mode,values:{...values},currency:cur,title:last.label+': '+last.value,time:Date.now()};
  history=[entry,...history.filter(h=>h.mode!==entry.mode||h.currency!==entry.currency||JSON.stringify(h.values)!==JSON.stringify(entry.values))].slice(0,20);
  stateText.textContent=persist(key+'.history',history)?'Calculation saved on this device.':'Could not save to device storage.';
  drawHistory();historyBox.open=true;
 },'ed-save');extras.append(saveBtn);
 function input(f){return document.getElementById('ed-'+f.id)}
 function initial(f){return Object.prototype.hasOwnProperty.call(drafts[mode]||{},f.id)?drafts[mode][f.id]:f.default??''}
 function buildFields(){
  form.replaceChildren();presets.replaceChildren();
  let groupName=null,groupContainer=form;
  for(const f of config.modes[mode].fields){
   if(f.group!==groupName){groupName=f.group;if(groupName){groupContainer=el('div','ed-input-group');groupContainer.append(el('h3','',groupName));form.append(groupContainer)}else groupContainer=form}
   let wrap=el('label','ed-field'),label=el('span','ed-label',f.label),hint=null,box=el('div','ed-input-box'),i=el(f.type==='select'?'select':'input');
   i.id='ed-'+f.id;i.name=f.id;wrap.htmlFor=i.id;
   if(f.type==='select'){for(const val of f.options){let o=el('option','',val);o.value=val;i.append(o)}}
   else if(f.type==='time')i.type='time';
   else{
    i.type='number';i.inputMode=f.integer?'numeric':'decimal';i.step=f.step;i.min=f.min;i.max=f.max;i.placeholder=f.optional?'Optional':'e.g. '+f.example;
    if(f.optional)label.append(el('span','ed-optional','optional'));
   }
   let raw=initial(f);if(f.type==='select'&&!f.options.includes(raw))raw=f.default??f.example;
   i.value=String(raw??'');if(f.type==='number')i.defaultValue=String(f.default??'');
   box.append(i);
   let unit=f.money&&config.currency?cur:f.unit;
   if(unit){let u=el('span','ed-unit',unit);if(f.money)u.dataset.moneyUnit='true';box.append(u)}
   wrap.append(label,box);
   if(f.hint){hint=el('span','ed-hint',f.hint);wrap.append(hint)}
   groupContainer.append(wrap);
   const values=config.presets?.[f.id];
   if(values&&f.type==='number'&&!(mode==='fixed'&&f.id==='tip')){
    const group=el('div','ed-preset-group');group.append(el('span','ed-preset-label',f.label));
    const list=el('div','ed-preset-chips');for(let v of values)list.append(makeBtn(String(v)+(f.unit==='%'||['pct','rate','second','tip'].includes(f.id)?'%':f.id==='mult'?'×':''),()=>{i.value=String(v);update()}));
    group.append(list);presets.append(group);
   }
  }
 }
 function capture(){
  const values={};for(const f of config.modes[mode].fields){const i=input(f);if(i)values[f.id]=i.value}
  drafts[mode]=values;return values
 }
 function update(){
  const values=capture();persist(key+'.draft',{mode,currency:cur,drafts});last=null;
  extras.replaceChildren(saveBtn);saveBtn.disabled=true;resultBtn.disabled=true;
  resultSection.classList.remove('ed-error');$('caption').textContent='RESULT';
  try{
   let r=Everyday.calculate(t.id,mode,values,cur);
   if(!r){notice('Enter all values','Use the example or enter your own figures.');return}
   last=r;$('caption').textContent=r.label;notice(r.value);
   let out=$('detail');out.replaceChildren();
   let metricGrid=el('div','ed-metrics');
   for(const metric of r.metrics){let card=el('div','ed-metric'),label=el('span','',metric.label),value=el('strong','',metric.value);card.append(label,document.createTextNode('\n'),value,document.createTextNode('\n'));metricGrid.append(card)}
   out.append(metricGrid);
   if(r.bars?.length){
    const picture=el('div','ed-breakdown'),track=el('div','ed-bar'),legend=el('div','ed-legend'),sum=r.bars.reduce((a,v)=>a+v.value,0);
    if(Number.isFinite(sum)&&sum>0){r.bars.forEach((x,i)=>{const color=['#4aace8','#edb45b','#79c7b4','#d194de','#ef8e9c','#a3afef','#67d8df','#b6d189'][i%8];let segment=el('div','ed-segment');segment.style.background=color;segment.style.flex=x.value/sum;track.append(segment);const leg=el('span'),swatch=el('i');swatch.style.background=color;leg.append(swatch,el('span','',x.label+' '+Math.round(x.value/sum*100)+'%'));legend.append(leg)});picture.append(track,legend);out.append(picture)}
   }
   out.append(el('p','ed-explain',r.explanation));saveBtn.disabled=false;resultBtn.disabled=false;
   if(r.table?.data?.length)drawTable(r.table);
  }catch(err){resultSection.classList.add('ed-error');notice('Check values',err.message||'Check the input range.')}
 }
 function drawTable(table){
  let panel=el('div','ed-table-block'),head=el('h3','','Detailed breakdown'),wrap=el('div','ed-table-scroll'),tab=el('table'),thead=el('thead'),tr=el('tr'),body=el('tbody');
  for(const x of table.headers){const th=el('th','',x);th.scope='col';tr.append(th)}thead.append(tr);tab.append(thead,body);
  let limit=12;const load=()=>{body.replaceChildren();for(const row of table.data.slice(0,limit)){let tr=el('tr');for(const x of row)tr.append(el('td','',x));body.append(tr)}};
  load();wrap.append(tab);panel.append(head,wrap);
  const actions=el('div','ed-actions');if(table.data.length>limit){let more=makeBtn('Show all '+table.data.length+' rows',()=>{limit=table.data.length;load();more.remove()});actions.append(more)}
  actions.append(makeBtn('Export CSV',()=>{try{const q=s=>'"'+String(s).replace(/"/g,'""')+'"';let csv=[table.headers,...table.data].map(row=>row.map(q).join(',')).join('\r\n');writeFile(table.filename,'text/csv',new Blob([csv],{type:'text/csv'}));stateText.textContent='Choose where to save the CSV.'}catch(e){stateText.textContent=e.message}}));panel.append(actions);extras.insertBefore(panel,saveBtn);
 }
 function drawHistory(){
  historyList.replaceChildren();historySummary.textContent='Saved calculations ('+history.length+')';
  if(!history.length){historyList.append(el('p','','No saved calculations yet. Use Save calculation to keep a result.'));return}
  for(const entry of history){
   let record=el('div','ed-record'),restore=makeBtn(entry.title,()=>{
    capture();mode=entry.mode;drafts[mode]={...entry.values};if(Everyday.currencies.includes(entry.currency))cur=entry.currency;
    if(modeSelect)modeSelect.value=mode;if(currencySelect)currencySelect.value=cur;
    buildFields();update();stateText.textContent='Saved calculation restored.';area.scrollIntoView({block:'start',behavior:'auto'})
   },'ed-record-main'),date=el('small','',Number.isFinite(entry.time)?new Date(entry.time).toLocaleString():''),remove=makeBtn('Remove',()=>{history=history.filter(v=>v!==entry);persist(key+'.history',history);drawHistory()});
   restore.append(date);remove.setAttribute('aria-label','Remove '+entry.title);record.append(restore,remove);historyList.append(record)
  }
  historyList.append(makeBtn('Clear saved calculations',()=>{if(!confirm('Clear saved calculations for this tool?'))return;history=[];persist(key+'.history',history);drawHistory()}));
 }
 area.oninput=()=>{stateText.textContent='';update()};
 // Select change handlers update directly, and ordinary edits use one input
 // callback. Keeping this callback on #body also preserves prior entry tests.
 buildFields();update();drawHistory();
}
