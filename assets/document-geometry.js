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
 // Build an orientation-constrained Hough map. Long faint page edges receive
 // votes even when strong printed strokes dominate a global histogram.
 function gradientPage(image,g){
  const {width:w,height:h,data:d}=image,n=w*h,diag=Math.ceil(Math.hypot(w,h)),rhoSize=2*diag+3,origin=diag+1,angles=90,step=Math.PI/angles
  const gx=new Float32Array(n),gy=new Float32Array(n),magnitude=new Float32Array(n),acc=new Float32Array(angles*rhoSize),cos=new Float32Array(angles),sin=new Float32Array(angles)
  for(let a=0;a<angles;a++){cos[a]=Math.cos(a*step);sin[a]=Math.sin(a*step)}
  // The strongest of luminance or the two opponent-colour derivatives is used.
  // This catches equally bright coloured surfaces without treating colour as grey.
  function opponent(i,ch){let k=i*4;return ch===0?g[i]:ch===1?(d[k]-d[k+2])*.55:(d[k+1]-(d[k]+d[k+2])*.5)*.62}
  for(let y=2;y<h-2;y++)for(let x=2;x<w-2;x++){
   let i=y*w+x,best=0,xx=0,yy=0
   for(let ch=0;ch<3;ch++){
    let dx=(opponent(i+1-w,ch)+2*opponent(i+1,ch)+opponent(i+1+w,ch)-opponent(i-1-w,ch)-2*opponent(i-1,ch)-opponent(i-1+w,ch))*.25
    let dy=(opponent(i+w-1,ch)+2*opponent(i+w,ch)+opponent(i+w+1,ch)-opponent(i-w-1,ch)-2*opponent(i-w,ch)-opponent(i-w+1,ch))*.25
    let v=dx*dx+dy*dy;if(v>best){best=v;xx=dx;yy=dy}
   }gx[i]=xx;gy[i]=yy;magnitude[i]=Math.sqrt(best)
  }
  // Nonmaximum suppression limits thick blurred borders and wood-grain textures.
  for(let y=3;y<h-3;y++)for(let x=3;x<w-3;x++){
   let i=y*w+x,m=magnitude[i];if(m<3.7)continue
   let dx=gx[i],dy=gy[i],ax=Math.abs(dx),ay=Math.abs(dy),sx=dx>0?1:-1,sy=dy>0?1:-1
   let k=ax>ay*2?sx:ay>ax*2?sy*w:sx+sy*w
   if(m<magnitude[i+k]*.86||m<magnitude[i-k]*.86)continue
   let angle=Math.atan2(dy,dx);if(angle<0)angle+=Math.PI;if(angle>=Math.PI)angle-=Math.PI
   let a=Math.round(angle/step),weight=Math.min(4.5,Math.sqrt(m)*.70+.65)
   for(let j=-2;j<=2;j++){let a2=(a+j+angles)%angles,r=Math.round(x*cos[a2]+y*sin[a2])+origin;if(r>=0&&r<rhoSize)acc[a2*rhoSize+r]+=weight*(1-.12*Math.abs(j))}
  }
  // Select peaks with angular and positional separation, allowing both opposing sides.
  let peaks=[],minVotes=Math.min(w,h)*.15
  for(let a=0;a<angles;a++)for(let r=1;r<rhoSize-1;r++){
   let v=acc[a*rhoSize+r];if(v<minVotes||v<acc[a*rhoSize+r-1]||v<acc[a*rhoSize+r+1])continue
   if(a>0&&v<acc[(a-1)*rhoSize+r])continue;if(a<angles-1&&v<acc[(a+1)*rhoSize+r])continue
   peaks.push({a,r:r-origin,v,c:cos[a],s:sin[a]})
  }
  peaks.sort((a,b)=>b.v-a.v)
  let lines=[];for(let p of peaks){if(lines.some(q=>{let da=Math.abs(p.a-q.a);return Math.min(da,angles-da)<4&&Math.abs(p.r-(da>angles/2?-q.r:q.r))<6}))continue;lines.push(p);if(lines.length>=42)break}
  if(lines.length<4)return null
  const angular=(a,b)=>{let n=Math.abs(a-b);return Math.min(n,angles-n)}
  const cx=(w-1)*.5,cy=(h-1)*.5
  let pairs=[]
  for(let i=0;i<lines.length;i++)for(let j=i+1;j<lines.length;j++){
   let a=lines[i],b=lines[j],diff=angular(a.a,b.a);if(diff>17)continue
   let sa=a.r-cx*a.c-cy*a.s,sb=b.r-cx*b.c-cy*b.s;if(a.c*b.c+a.s*b.s<0)sb=-sb
   let gap=Math.abs(sa-sb);if(gap<Math.min(w,h)*.26||gap>diag*.99)continue
   pairs.push({a,b,score:Math.min(a.v,b.v)*.8+Math.max(a.v,b.v)*.2+gap*.20})
  }
  pairs.sort((a,b)=>b.score-a.score);pairs=pairs.slice(0,60)
  function intersect(a,b){let den=a.c*b.s-b.c*a.s;if(Math.abs(den)<.3)return null;return{x:(a.r*b.s-b.r*a.s)/den,y:(a.c*b.r-b.c*a.r)/den}}
  function side(a,b){
   let dx=b.x-a.x,dy=b.y-a.y,len=Math.hypot(dx,dy),nx=-dy/len,ny=dx/len,ok=0,consistent=0,polarity=0,sum=0,last=0,run=0,maxRun=0
   // Ignore the final few corner pixels: they are where two edge directions meet.
   for(let j=1;j<=20;j++){
    let x=a.x+dx*j/21,y=a.y+dy*j/21,best=0,signed=0
    for(let f=-3;f<=3;f++){let ix=Math.round(x+nx*f),iy=Math.round(y+ny*f);if(ix<2||ix>=w-2||iy<2||iy>=h-2)continue
      let p=iy*w+ix,m=magnitude[p],dot=gx[p]*nx+gy[p]*ny,perp=Math.abs(dot);if(m>=3.7&&perp/m>.79&&perp>best){best=perp;signed=dot}
    }
    if(best>4.0){ok++;sum+=Math.min(16,best);polarity+=Math.sign(signed);last=Math.sign(signed);run++;maxRun=Math.max(maxRun,run)}else{run=0;last=0}
   }
   return {support:ok/20,polarity:Math.abs(polarity)/Math.max(1,ok),strength:sum/20,run:maxRun/20}
  }
  let found=null,best=0,runner=null
  // Candidate intersections are tested only after geometry and border checks. A real
  // boundary needs evidence along ALL sides; we do not guess when a page is cropped.
  for(let i=0;i<pairs.length;i++)for(let j=i+1;j<pairs.length;j++){
   let u=pairs[i],v=pairs[j],a=u.a,b=u.b,c=v.a,e=v.b;if(angular(a.a,c.a)<20||angular(a.a,e.a)<20||angular(b.a,c.a)<20||angular(b.a,e.a)<20)continue
   let p=[intersect(a,c),intersect(a,e),intersect(b,e),intersect(b,c)],mx=Math.max(3,w*.017),my=Math.max(3,h*.017);if(p.some(t=>!t||t.x<mx||t.y<my||t.x>w-1-mx||t.y>h-1-my))continue
   let center={x:p.reduce((z,t)=>z+t.x,0)*.25,y:p.reduce((z,t)=>z+t.y,0)*.25}
   p.sort((a,b)=>Math.atan2(a.y-center.y,a.x-center.x)-Math.atan2(b.y-center.y,b.x-center.x))
   let q=order(p.map(t=>({x:t.x/(w-1),y:t.y/(h-1)})));if(!valid(q))continue
   let ratio=area(p)/n;if(ratio<.20||ratio>.93||Math.min(...p.map((z,i)=>dist(z,p[(i+1)%4])))<Math.min(w,h)*.27)continue
   let ss=p.map((z,i)=>side(z,p[(i+1)%4])),lo=Math.min(...ss.map(s=>s.support)),mean=ss.reduce((s,v)=>s+v.support,0)*.25,pol=ss.reduce((s,v)=>s+v.polarity,0)*.25,leastPol=Math.min(...ss.map(s=>s.polarity)),strength=ss.reduce((s,v)=>s+v.strength,0)*.25
   if(lo<.50||mean<.72||pol<.53||leastPol<.22||strength<3.3)continue
   let quality=mean*.53+lo*.17+pol*.12+Math.min(1,ratio/.70)*.18
   if(quality>best){runner=found;best=quality;found={corners:q,confidence:quality,method:'edge-lines'}}else if(!runner||quality>runner.confidence)runner={corners:q,confidence:quality}
  }
  // Ambiguous, similarly supported rectangles are not safe to crop automatically.
  if(found&&runner&&runner.confidence>best-.018&&area(found.corners)>.20){let delta=found.corners.reduce((s,p,i)=>s+dist(p,runner.corners[i]),0)*.25;if(delta>.11)return null}
  return found
 }
 function detectBase(image){
  const {width:w,height:h,data:d}=image,n=w*h;if(w<20||h<20)return null
  const raw=new Uint8Array(n),g=new Uint8Array(n),hist=new Int32Array(256)
  for(let i=0;i<n;i++)raw[i]=(d[4*i]*54+d[4*i+1]*183+d[4*i+2]*19)>>8
  // A small blur makes printed text and camera noise less likely to sever the paper region.
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){let i=y*w+x;let v=(raw[i]*4+raw[y*w+Math.max(x-1,0)]+raw[y*w+Math.min(x+1,w-1)]+raw[Math.max(y-1,0)*w+x]+raw[Math.min(y+1,h-1)*w+x])>>3;g[i]=v;hist[v]++}
  let sum=0;for(let i=0;i<256;i++)sum+=i*hist[i]
  let a=0,s=0,best=-1,otsu=128
  for(let i=0;i<256;i++){a+=hist[i];s+=hist[i]*i;if(!a||a===n)continue;let v=a*(n-a)*(s/a-(sum-s)/(n-a))**2;if(v>best){best=v;otsu=i}}
  function quant(p){let c=0;for(let i=0;i<256;i++){c+=hist[i];if(c>=n*p)return i}return 255}
  const lo=quant(.08),hi=quant(.92);if(hi-lo<15)return gradientPage(image,g)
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
    if(quality>score){score=quality;found={corners:q,confidence:quality,method:'contour'}}
   }
  }
  // High-contrast intact contours are inexpensive and reliable. When lighting
  // splits a page into multiple regions or its surface matches the desk, compare
  // long coherent line evidence instead of discarding it outright.
  if(found&&score>=.85)return found
  const lines=gradientPage(image,g)
  if(lines&&(!found||lines.confidence>=score-.035&&area(lines.corners)>area(found.corners)*1.035||lines.confidence>score+.06))return lines
  return found&&score>=.69?found:null
 }
 // Refine the four fitted borders against local image gradients, using many
 // independent edge samples. This corrects quantized Hough and hull corners.
 function refine(image,hit){
  let {width:w,height:h,data}=image,q=hit.corners.map(p=>({x:p.x*(w-1),y:p.y*(h-1)}))
  const lum=(x,y)=>{let k=(Math.round(clamp(y,0,h-1))*w+Math.round(clamp(x,0,w-1)))*4;return (data[k]*54+data[k+1]*183+data[k+2]*19)/256}
  let result=[],maxOffset=Math.max(3,Math.round(Math.min(w,h)*.024))
  for(let i=0;i<4;i++){
   let a=q[i],b=q[(i+1)%4],dx=b.x-a.x,dy=b.y-a.y,len=Math.hypot(dx,dy),nx=-dy/len,ny=dx/len,pts=[]
   for(let j=2;j<39;j++){
    let u=j/40,x=a.x+dx*u,y=a.y+dy*u,best=0,k=0,pol=0
    for(let f=-maxOffset;f<=maxOffset;f++){
     let z=lum(x+nx*(f+1.5),y+ny*(f+1.5))-lum(x+nx*(f-1.5),y+ny*(f-1.5)),score=Math.abs(z)/(1+Math.abs(f)*.09)
     if(score>best){best=score;k=f;pol=Math.sign(z)}
    }
    if(best>=5)pts.push({u,k,pol})
   }
   if(pts.length<19){result.push({a,b});continue}
   let polarity=Math.sign(pts.reduce((z,p)=>z+p.pol,0));pts=pts.filter(p=>p.pol===polarity)
   if(pts.length<17){result.push({a,b});continue}
   // Median of pairwise slopes rejects printed strokes and shadow crossings.
   let slopes=[];for(let j=0;j<pts.length;j++)for(let k=j+1;k<pts.length;k++)if(pts[k].u-pts[j].u>.28)slopes.push((pts[k].k-pts[j].k)/(pts[k].u-pts[j].u))
   const median=a=>{a.sort((a,b)=>a-b);return a[Math.floor(a.length/2)]}
   if(!slopes.length){result.push({a,b});continue}
   let slope=median(slopes),offset=median(pts.map(p=>p.k-slope*p.u)),err=median(pts.map(p=>Math.abs(p.k-offset-slope*p.u)))
   if(err>2.5||Math.abs(offset)>maxOffset||Math.abs(offset+slope)>maxOffset){result.push({a,b});continue}
   result.push({a:{x:a.x+nx*offset,y:a.y+ny*offset},b:{x:b.x+nx*(offset+slope),y:b.y+ny*(offset+slope)}})
  }
  let out=result.map((l,i)=>{let m=result[(i+3)%4],dx=l.b.x-l.a.x,dy=l.b.y-l.a.y,ex=m.b.x-m.a.x,ey=m.b.y-m.a.y,z=dx*ey-dy*ex;if(Math.abs(z)<1)return hit.corners[i];let t=((m.a.x-l.a.x)*ey-(m.a.y-l.a.y)*ex)/z;return{x:(l.a.x+t*dx)/(w-1),y:(l.a.y+t*dy)/(h-1)}})
  return valid(out)&&out.every((p,i)=>dist(p,hit.corners[i])<.045)&&area(out)>.96*area(hit.corners)?{...hit,corners:out}:hit
 }
 function detect(image){
  let hit=detectBase(image)
  // A second pass for broad illumination changes. Suppress very low-frequency
  // gradients without flattening the physical paper-to-table boundary.
  if(!hit||hit.confidence<.78){
   let {width:w,height:h,data:d}=image,rs=Math.max(8,Math.round(Math.min(w,h)*.13)),sum=new Float64Array((w+1)*(h+1)),n=w*h
   for(let y=0;y<h;y++){let row=0;for(let x=0;x<w;x++){let i=(y*w+x)*4;row+=(d[i]*54+d[i+1]*183+d[i+2]*19)/256;sum[(y+1)*(w+1)+x+1]=sum[y*(w+1)+x+1]+row}}
   let out=new Uint8ClampedArray(d.length)
   for(let y=0;y<h;y++)for(let x=0;x<w;x++){let u=Math.max(0,x-rs),v=Math.max(0,y-rs),a=Math.min(w,x+rs+1),b=Math.min(h,y+rs+1),avg=(sum[b*(w+1)+a]-sum[v*(w+1)+a]-sum[b*(w+1)+u]+sum[v*(w+1)+u])/((a-u)*(b-v)),i=(y*w+x)*4
    let delta=clamp((145-avg)*.65,-58,78);for(let ch=0;ch<3;ch++)out[i+ch]=d[i+ch]+delta;out[i+3]=255
   }
   let alt=detectBase({width:w,height:h,data:out})
   // Require original, unmodified edge support; low-frequency correction alone
   // must not manufacture an automatic crop from a blank or incomplete scene.
   if(alt&&alt.confidence>.78&&(!hit||alt.confidence>hit.confidence+.035)){
    const g=new Uint8Array(n);for(let i=0;i<n;i++)g[i]=(d[i*4]*54+d[i*4+1]*183+d[i*4+2]*19)>>8
    let raw=gradientPage(image,g)
    if(raw&&raw.corners.every((p,i)=>dist(p,alt.corners[i])<.065))hit={...raw,confidence:Math.max(raw.confidence,alt.confidence*.96)}
   }
  }
  return hit?refine(image,hit):null
 }
 function rectify(src,q,maxSide=4000){
  if(!valid(q))throw Error('Keep the four corners in order around the page.')
  let sw=src.width,sh=src.height,p=q.map(p=>({x:p.x*(sw-1),y:p.y*(sh-1)}))
  let wd=Math.max(dist(p[0],p[1]),dist(p[3],p[2])),ht=Math.max(dist(p[0],p[3]),dist(p[1],p[2])),scale=Math.min(1,maxSide/Math.max(wd,ht)),w=Math.max(2,Math.round((wd+1)*scale)),h=Math.max(2,Math.round((ht+1)*scale))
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
 // Local illumination map: downsample upper paper quantiles, then close
 // narrow dark ink strokes and crease shadows using a separable max/min filter.
 // The map tracks broad shadows rather than averaging them across the page.
 function lighting(src){
  let {width:w,height:h,data}=src,scale=Math.min(1,440/Math.max(w,h)),mw=Math.max(2,Math.round(w*scale)),mh=Math.max(2,Math.round(h*scale)),grid=new Float32Array(mw*mh),hist=new Uint32Array(256),count=0
  for(let y=0;y<mh;y++)for(let x=0;x<mw;x++){
   let a=Math.floor(x*w/mw),b=Math.max(a+1,Math.floor((x+1)*w/mw)),c=Math.floor(y*h/mh),e=Math.max(c+1,Math.floor((y+1)*h/mh)),v=0
   // Maximum of five spaced samples, including the centre, retains paper
   // references between the letters without allocating a full-size histogram.
   for(let [u,z] of [[.5,.5],[.2,.2],[.8,.2],[.2,.8],[.8,.8]]){let i=(Math.min(h-1,Math.floor(c+(e-c)*z))*w+Math.min(w-1,Math.floor(a+(b-a)*u)))*4,r=data[i],g=data[i+1],b2=data[i+2],l=(r*54+g*183+b2*19)>>8;v=Math.max(v,l);if(Math.max(r,g,b2)-Math.min(r,g,b2)<48){hist[l]++;count++}}
   grid[y*mw+x]=v
  }
  let white=0,seen=0;for(let z=255;z>=0;z--){seen+=hist[z];if(seen>=count*.16){white=z;break}}
  // Sliding extrema in O(pixels), including correct repeated edge values.
  const extrem=(a,width,height,r,maximum,vertical)=>{
   let b=new Float32Array(a.length),n=vertical?height:width,m=vertical?width:height,deque=new Int32Array(n+2*r+2)
   for(let t=0;t<m;t++){let start=0,end=0,get=i=>a[vertical?clamp(i,0,n-1)*width+t:t*width+clamp(i,0,n-1)]
    for(let i=-r;i<n+r;i++){let v=get(i);while(end>start&&(maximum?get(deque[end-1])<=v:get(deque[end-1])>=v))end--;deque[end++]=i
     while(end>start&&deque[start]<i-2*r)start++
     if(i>=r){let j=i-r;b[vertical?j*width+t:t*width+j]=get(deque[start])}
    }
   }return b
  }
  const radius=Math.max(4,Math.round(Math.min(mw,mh)*.035))
  let bg=extrem(extrem(grid,mw,mh,radius,true,false),mw,mh,radius,true,true)
  bg=extrem(extrem(bg,mw,mh,radius,false,false),mw,mh,radius,false,true)
  // A narrow fold can be darker than surrounding paper. Closing restores
  // the local reference under it; broad shadows retain their own reference.
  // Do not infer paper in a large dark photograph; cap the compensation.
  // Recover narrow, continuous vertical fold shadows from robust column
  // statistics. Text occupies a minority of a typical column; do not
  // compensate isolated dark marks or two-sided dark photographic pages.
  if(white>=132){
   // Recover narrow continuous folds along either page axis. Broad
   // darker areas, isolated dark marks and boundary shadows are not creases.
   function creases(vertical){
    let n=vertical?mw:mh,m=vertical?mh:mw,factors=new Float32Array(n).fill(1),idx=(a,b)=>vertical?b*mw+a:a*mw+b
    for(let a=0;a<n;a++){
     let ratios=[];for(let b=Math.floor(m*.08);b<m*.92;b++){let i=idx(a,b);if(bg[i]>75)ratios.push(grid[i]/bg[i])}
     ratios.sort((a,b)=>a-b);let v=ratios[Math.floor(ratios.length*.67)];if(v>.42&&v<.93)factors[a]=v
    }
    for(let a=1;a<n-1;){if(factors[a]>=.95){a++;continue}let left=a;while(a<n-1&&factors[a]<.95)a++;
     let len=a-left,max=Math.max(3,Math.floor(n*.06));if(len<2||len>max||left<=1||a>=n-1)continue
     for(let x=left;x<a;x++)for(let y=0;y<m;y++)bg[idx(x,y)]*=factors[x]
    }
   }
   creases(true);creases(false)
  }
  const minRef=Math.max(52,white*.24)
  const at=(x,y)=>{
   let u=clamp((x+.5)/w*mw-.5,0,mw-1),v=clamp((y+.5)/h*mh-.5,0,mh-1),ix=u|0,iy=v|0,fx=u-ix,fy=v-iy,j=Math.min(ix+1,mw-1),k=Math.min(iy+1,mh-1)
   return Math.max(minRef,(bg[iy*mw+ix]*(1-fx)+bg[iy*mw+j]*fx)*(1-fy)+(bg[k*mw+ix]*(1-fx)+bg[k*mw+j]*fx)*fy)
  }
  return {at,white,mw,mh}
 }
 // Estimate modest page curvature from repeated horizontal text baselines,
 // not from arbitrary graphics. Accept only coherent repeated correlations.
 function flatten(src){
  let {width:w,height:h,data:d}=src;if(w<180||h<240)return {image:src,applied:false}
  let scale=Math.min(1,320/w,550/h),a=Math.max(2,Math.round(w*scale)),b=Math.max(2,Math.round(h*scale)),strips=9,profile=Array.from({length:strips},()=>new Float32Array(b)),ink=lighting(src)
  for(let y=0;y<b;y++)for(let x=0;x<a;x++){
   let px=Math.min(w-1,Math.floor((x+.5)*w/a)),py=Math.min(h-1,Math.floor((y+.5)*h/b)),i=(py*w+px)*4,l=(d[i]*54+d[i+1]*183+d[i+2]*19)/256,sat=Math.max(d[i],d[i+1],d[i+2])-Math.min(d[i],d[i+1],d[i+2])
   if(sat<55){let v=l/ink.at(px,py);if(v<.80)profile[Math.min(strips-1,Math.floor(x*strips/a))][y]+=Math.min(.65,.80-v)}
  }
  // Derivatives of horizontal projections highlight baselines and ignore
  // broad dark regions. Correlations must agree in independent row blocks.
  for(let x=0;x<strips;x++){let p=profile[x],q=p.slice();for(let y=2;y<b-2;y++)p[y]=(q[y+1]+q[y+2]-q[y-1]-q[y-2])*.5}
  let ref=profile[4],shift=new Float32Array(strips).fill(NaN);shift[4]=0
  const radius=Math.max(3,Math.floor(b*.045)),block=Math.floor(b*.24)
  for(let x=0;x<strips;x++)if(x!==4){
   let p=profile[x],votes=[]
   for(let t=0;t<3;t++){
    let lo=Math.floor(b*.12)+t*block,hi=Math.min(b-radius-3,lo+block),scores=[]
    for(let z=-radius;z<=radius;z++){let xy=0,xx=0,yy=0;for(let j=Math.max(lo,radius+3);j<hi;j++){let r=ref[j],s=p[j+z];xy+=r*s;xx+=r*r;yy+=s*s}scores.push({z,v:xx>1&&yy>1?xy/Math.sqrt(xx*yy):0})}
    scores.sort((a,b)=>b.v-a.v);let best=scores[0],runner=scores.find(q=>Math.abs(q.z-best.z)>2)
    if(best.v>.48&&best.v-(runner?.v||0)>.085)votes.push(best.z)
   }
   if(votes.length>=2&&Math.max(...votes)-Math.min(...votes)<=3)shift[x]=votes.reduce((a,b)=>a+b,0)/votes.length
  }
  let measured=Array.from(shift).filter(Number.isFinite)
  if(measured.length<5||!Array.from(shift.slice(0,4)).some(Number.isFinite)||!Array.from(shift.slice(5)).some(Number.isFinite)||Math.max(...measured.map(Math.abs))<2.5)return {image:src,applied:false}
  for(let i=0;i<strips;i++)if(!Number.isFinite(shift[i])){let l=i-1,r=i+1;while(l>=0&&!Number.isFinite(shift[l]))l--;while(r<strips&&!Number.isFinite(shift[r]))r++;shift[i]=l<0?shift[r]:r>=strips?shift[l]:shift[l]+(shift[r]-shift[l])*(i-l)/(r-l)}
  if(shift.some((x,i)=>i>0&&Math.abs(x-shift[i-1])>radius*.72))return {image:src,applied:false}
  // A subpixel vertical displacement, tapered at top/bottom so no pixels
  // fall outside the crop. This is conservative text dewarping, not inpainting.
  let out=new Uint8ClampedArray(d.length)
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){
   let u=clamp((x+.5)/w*strips-.5,0,strips-1),i=u|0,k=Math.min(i+1,strips-1),dx=(shift[i]*(1-u+i)+shift[k]*(u-i))*h/b,taper=Math.min(1,y/(h*.10),(h-1-y)/(h*.10)),v=clamp(y+dx*taper,0,h-1),j=v|0,f=v-j,p=(j*w+x)*4,q=(Math.min(j+1,h-1)*w+x)*4,to=(y*w+x)*4
   for(let c=0;c<3;c++)out[to+c]=d[p+c]*(1-f)+d[q+c]*f;out[to+3]=255
  }
  return {image:{width:w,height:h,data:out},applied:true}
 }
 function enhance(src,mode='color'){
  if(mode==='original')return src
  const {width:w,height:h,data}=src,light=lighting(src),dark=light.white<132,output=new Uint8ClampedArray(data.length)
  const luma=(x,y)=>{let i=(clamp(y,0,h-1)*w+clamp(x,0,w-1))*4;return (data[i]*54+data[i+1]*183+data[i+2]*19)/256}
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){
   let i=(y*w+x)*4,r=data[i],g=data[i+1],b=data[i+2],l=(r*54+g*183+b*19)/256,sat=Math.max(r,g,b)-Math.min(r,g,b),bg=light.at(x,y),ratio=l/bg
   let near=(luma(x-1,y)+luma(x+1,y)+luma(x,y-1)+luma(x,y+1))*.25,detail=Math.abs(l-near)>3?clamp((l-near)*.5,-20,20):0
   // A local white reference lifts shaded paper while dark ink stays dark.
   // Gamma and toe increase readability without whitewashing coloured graphics.
   let target=dark?clamp((l-126)*1.06+126+detail,0,255):clamp(Math.pow(clamp((ratio-.10)/.82,0,1),1.26)*255+detail,0,255)
   if(mode==='bw'){target=dark?(target<145?0:255):(ratio<.70?0:255);output[i]=output[i+1]=output[i+2]=target}
   else if(mode==='gray')output[i]=output[i+1]=output[i+2]=target
   else {
    let weight=(mode==='gentle'?.55:1)*(1-Math.min(.93,sat/90)),delta=(target-l)*weight
    if(sat>32&&delta>0)delta=Math.min(delta,(255-Math.max(r,g,b))*.60)
    output[i]=clamp(r+delta,0,255);output[i+1]=clamp(g+delta,0,255);output[i+2]=clamp(b+delta,0,255)
   }
   output[i+3]=255
  }return {width:w,height:h,data:output}
 }
 return {detect,rectify,enhance,flatten,valid,full,area}
})()
if(typeof module!=='undefined')module.exports=DocumentScan

