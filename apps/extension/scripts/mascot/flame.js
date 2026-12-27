// Prototype of the new mascot: one silhouette, one colour mesh.
// The outline is a path that bends; the colour is a small picture worked out from a mesh of points, bent the same way.
// The bend is the one in native/shared Mascot.kt, on a frame of 1000 by 1000.
const BY = 845, H = 725;
// Each view is one closed outline with its eyes and its colour mesh: [x, y, colour], read from the owner's reference.
// gap: where two flames meet; the edge light fades there.
const VIEWS = {
  depan: { bx:500, eyes:[[404,640,54,82,4,-1],[596,640,54,82,-4,1]], gap:[[350,350],[645,350]], sigma:40,
    s:[566,96,567.9,98.3,568.9,101.2,569.6,104.1,573.7,122.9,568.4,142.4,567.4,161.6,566,189.8,568.4,218.2,575.4,245.5,581.9,271,591.7,295.9,605.7,318.3,612.2,328.7,619.4,339,629.5,345.8,633.1,348.3,637.1,350.2,641.4,350.6,644.5,350.9,647.7,350.4,650.5,349.3,656.4,346.9,661.2,342.3,665.4,337.5,682.5,318.4,695.8,296,715.1,279.2,725.3,270.3,736.8,262.5,749.7,258.3,755.3,256.5,761.2,255.3,767,256.1,769.9,256.5,772.7,257.5,775.1,259.2,777.4,260.9,779.2,263.3,780.4,265.9,783.9,273.5,783.8,282.3,783.7,290.7,783.4,325.6,781.2,360.7,786.6,395.2,793.5,440,808.1,483.2,815.8,527.8,820.9,557.4,823.1,587.7,819.6,617.6,816.7,642.1,810,666.3,799.2,688.6,788.3,710.9,773.5,731.1,756,748.7,736,768.7,712.6,785.2,687.5,798.4,658.1,813.8,626.4,824.7,594,831.8,559.1,839.5,523.4,842.7,487.7,841.7,452.1,840.8,416.5,835.6,382.2,825.9,351.6,817.2,321.9,804.9,294.7,788.3,271.2,773.9,249.5,756.3,231.6,735.3,215.9,717,203.2,696.2,194.3,673.8,185,650.1,180.1,624.8,179,599.3,177.5,566.2,182.4,533.1,189.6,500.8,199.1,458,212.3,415.8,216.2,372.2,219,341.6,214.3,310.6,216.6,280,217,274.4,217.8,268.6,220.8,263.8,222.2,261.5,224.1,259.6,226.4,258.3,229.1,256.7,232.4,256,235.5,255.9,242.9,255.5,250.1,257.8,256.8,260.7,271.2,267.1,283.7,277.2,294.7,288.5,310.5,304.9,321.3,325.6,337.6,341.6,340.3,344.2,343.3,346.7,346.9,347.7,348.5,348.2,350.2,348.3,351.8,347.9,354,347.4,356,346.2,357.6,344.7,363.1,339.7,366.2,332.6,369.1,325.8,383,293,390.7,257.8,406.1,225.6,419,198.6,435.9,173.4,456.1,151.3,473.2,132.7,492.5,116,514.5,103.7,525.2,97.6,536.6,92.1,548.9,90.9,552.8,90.5,556.8,90.5,560.4,92,562.6,92.8,564.5,94.2,566,96],
    mesh:[[548,112,"FFE768"],[520,160,"FFE566"],[470,205,"FFE468"],[500,240,"FFE062"],[455,265,"FFDC64"],[560,170,"FFDA52"],[578,225,"FFBE36"],[590,275,"FFA62C"],[540,280,"FFCB4C"],[500,320,"FFCF58"],[430,325,"FFD062"],[565,335,"FF9E30"],[615,330,"FF8F2C"],[540,375,"FF9A38"],[620,390,"FF7A2C"],[590,430,"FF7030"],[648,430,"FF6A2E"],[225,262,"FFD468"],[222,315,"FFCE68"],[262,290,"FFC25A"],[300,325,"FFAC46"],[270,360,"FFBC5A"],[345,400,"FFA446"],[218,390,"FFC86C"],[290,425,"FFBC64"],[380,390,"FFC562"],[440,390,"FFC75E"],[400,440,"FFBE64"],[480,410,"FFB450"],[340,470,"FFB868"],[215,470,"FFBA62"],[250,520,"FFB064"],[440,490,"FFA452"],[380,530,"FF9F54"],[510,470,"FF9440"],[300,560,"FF9A50"],[200,560,"FFA652"],[480,545,"FF8242"],[770,255,"FFC464"],[735,290,"FFBE60"],[705,335,"FFA650"],[745,345,"FFA250"],[785,320,"FF9440"],[700,400,"FF8C46"],[745,410,"FF8E4C"],[795,390,"FF7C38"],[690,460,"FF7440"],[750,480,"FF7442"],[805,480,"FF6A38"],[620,490,"FF6834"],[560,530,"FF6E38"],[660,540,"FF6440"],[740,560,"FD5A3A"],[805,570,"FC5E3A"],[500,610,"FF6246"],[500,680,"FF5A4A"],[590,560,"FF6440"],[690,610,"FE5640"],[760,640,"F84F38"],[690,690,"FA4F40"],[600,740,"FC5246"],[500,745,"FF5C4C"],[400,740,"FF6A4A"],[300,660,"FF8048"],[205,650,"FF9648"],[255,720,"FF8648"],[320,755,"FD7A48"],[740,725,"F45238"],[400,800,"FA7448"],[500,810,"F86A44"],[600,805,"F46040"],[680,775,"F2583A"]] },
  samping: { bx:500, eyes:[[320,598,48,88,6,-1],[491,622,58,96,5,1]], gap:[[676.9,478.4]], sigma:27,
    s:[575.4,120,645,154.8,711.7,253.4,711.7,340.4,711.7,398.4,694.3,439,676.9,478.4,714.6,479.6,755.2,433.2,770.9,385.1,801.6,433.2,816.1,497,814.9,549.2,813.2,723.2,679.8,845,500,845,320.2,845,185.6,734.8,185.6,595.6,185.6,479.6,273.8,381,389.8,325.9,482.6,282.4,572.5,241.8,575.4,120],
    mesh:[[605,173,"FBE367"],[595,219,"FDE05E"],[647,219,"F9D455"],[563,257,"FDE26B"],[605,260,"FEDB60"],[654,267,"FDBE38"],[480,302,"FDD064"],[522,302,"FDD661"],[563,299,"FEDA6A"],[605,299,"FDCD56"],[650,306,"FDAF32"],[438,340,"FDCD66"],[480,340,"FECD5F"],[522,340,"FFD361"],[563,340,"FDD060"],[605,340,"FDB33E"],[654,347,"FC9A2F"],[354,382,"FDC56B"],[396,382,"FEC668"],[438,382,"FECA69"],[480,382,"FEC863"],[522,382,"FDBF58"],[563,382,"FDAF42"],[605,382,"FC9D34"],[654,389,"FC862E"],[313,424,"FDB65E"],[354,424,"FEBD67"],[396,424,"FEC26F"],[438,424,"FDBC65"],[480,424,"FDB154"],[522,424,"FDA242"],[563,424,"FD9837"],[605,424,"FC8632"],[647,427,"FC732F"],[271,466,"FDAA53"],[313,466,"FEA956"],[354,466,"FDB062"],[396,466,"FDAD61"],[438,466,"FCA356"],[480,466,"FD9746"],[522,466,"FD8D3B"],[563,466,"FD8436"],[605,466,"FC7232"],[647,469,"FC6D32"],[765,445,"FCB562"],[229,514,"FCAA5A"],[271,501,"FD9E4C"],[396,501,"FD9450"],[438,494,"FD9049"],[563,507,"FD7539"],[605,507,"FD6D36"],[647,507,"FC6F37"],[689,507,"FC8342"],[730,507,"FC9D59"],[772,507,"FB914B"],[229,558,"FD9A47"],[396,549,"FD7643"],[605,549,"FC693C"],[647,549,"FD6C3D"],[689,549,"FD7A47"],[730,549,"FD8752"],[772,549,"FB743D"],[229,594,"FC9244"],[396,591,"FC6743"],[605,591,"FD6042"],[647,591,"FD6342"],[689,591,"FC6A44"],[730,591,"FC6340"],[769,591,"F96538"],[229,636,"FD9248"],[396,633,"FE6249"],[605,633,"FD5945"],[647,633,"FD5B45"],[689,633,"FB5941"],[730,633,"F95638"],[250,678,"FC904A"],[396,675,"FC634A"],[567,675,"FB594B"],[605,675,"FD5849"],[647,675,"FA5643"],[689,675,"F7513C"],[723,678,"F5583A"],[271,716,"FC8947"],[313,723,"FC7F46"],[354,716,"FD7749"],[396,716,"FD6F4C"],[438,732,"FA6C4B"],[563,716,"FC624D"],[605,716,"F85D47"],[647,716,"F4583F"],[682,723,"F05C3A"],[323,762,"FA8248"],[354,758,"FA7B46"],[396,758,"FB7948"],[438,758,"F97649"],[480,758,"F87349"],[522,758,"F76E47"],[563,758,"F46742"],[605,758,"F0633D"],[410,796,"F6854B"],[438,796,"F47E45"],[480,800,"F27941"],[522,796,"F0773F"]] },
};
let V = VIEWS.depan;
const smooth = (a,b,x) => { const t = Math.min(1, Math.max(0,(x-a)/(b-a))); return t*t*(3-2*t); };
const mix = (a,b,t) => a+(b-a)*t;

function bend(x, y, p) {
  const h = Math.max(0,(BY-y)/H), tall = 1+p.stretch, top = smooth(.45,1,h), top2 = top*top, above = smooth(.12,.9,h);
  const ripple = p.wave*h*Math.sin(2*Math.PI*(1.15*h-p.phase));
  const wide = Math.pow(tall,-.85)*(1+p.puff*smooth(.3,1,h)-.3*p.rise*above);
  // The two side flames flick on their own, a little behind the tall one.
  const r = smooth(600,750,x)*smooth(.4,.74,h), l = smooth(400,250,x)*smooth(.4,.74,h);
  const flick = r*p.flick*Math.sin(2*Math.PI*(p.phase*1.3-.35)) + l*p.flick*Math.sin(2*Math.PI*(p.phase*1.1-.6));
  // Like ears: up when it is startled, down and outwards when it is sad.
  return [V.bx+(x-V.bx)*wide+H*(p.lean*Math.pow(h,1.6)+p.tip*top2+ripple+p.droop*.45*top2+flick-p.ear*.04*(r-l)),
          BY-(BY-y)*tall+H*(p.droop*top2-p.rise*above*h+Math.abs(flick)*.4+(p.droop*.16-p.ear*.062)*(r+l))];
}
function path(c, pts) {
  c.beginPath(); c.moveTo(pts[0],pts[1]);
  for (let i=2;i<pts.length;i+=6) c.bezierCurveTo(pts[i],pts[i+1],pts[i+2],pts[i+3],pts[i+4],pts[i+5]);
  c.closePath();
}
const bent = (s,p) => { const o=[]; for (let i=0;i<s.length;i+=2) o.push(...bend(s[i],s[i+1],p)); return o; };

// Mixing happens in OKLab: halfway between coral and yellow stays a clean orange instead of turning muddy.
const toLin = v => v<=.04045 ? v/12.92 : Math.pow((v+.055)/1.055,2.4), toS = v => v<=.0031308 ? v*12.92 : 1.055*Math.pow(v,1/2.4)-.055;
function lab(h) { const [r,g,b]=[1,3,5].map(i=>toLin(parseInt(h.slice(i,i+2),16)/255));
  const l=Math.cbrt(.4122214708*r+.5363325363*g+.0514459929*b), m=Math.cbrt(.2119034982*r+.6806995451*g+.1073969566*b), s=Math.cbrt(.0883024619*r+.2817188376*g+.6299787005*b);
  return [.2104542553*l+.793617785*m-.0040720468*s, 1.9779984951*l-2.428592205*m+.4505937099*s, .0259040371*l+.7827717662*m-.808675766*s]; }
function rgb([L,A,B]) { const l=(L+.3963377774*A+.2158037573*B)**3, m=(L-.1055613458*A-.0638541728*B)**3, s=(L-.0894841775*A-1.291485548*B)**3;
  return [4.0767416621*l-3.3077115913*m+.2309699292*s, -1.2684380046*l+2.6097574011*m-.3413193965*s, -.0041960863*l-.7034186147*m+1.707614701*s].map(v=>255*Math.min(1,Math.max(0,toS(Math.max(0,v))))); }
const col = (h,a=1) => `rgba(${[1,3,5].map(i=>parseInt(h.slice(i,i+2),16)).join(',')},${+a.toFixed(4)})`;
// What a mood does to every colour of the mesh: it leans towards one colour by a share, and keeps part of its chroma.
const TINT = { normal:['#FF8A40',0,1], bright:['#FFD552',.26,1], alarm:['#F0382C',.42,1.02], dim:['#D98A66',.34,.74], blue:['#DB6A72',.44,.86] };
const tint = ([L,A,B],[to,k,ch]) => { const q=lab(to); return [mix(L,q[0],k),mix(A,q[1],k)*ch,mix(B,q[2],k)*ch]; };
const FRAME = [40,20,920,288], [X0,Y0,W,N] = FRAME, SKIN = new Map();
// The skin of a view: the mesh melted into one surface, and a pale light that follows the whole outline.
function skin(view, mood) {
  const key=view+mood; if (SKIN.has(key)) return SKIN.get(key);
  const v=VIEWS[view], [X0,Y0,W,N]=v.frame||FRAME, k0=v.rim||1, T=TINT[mood], pts=v.mesh.map(([x,y,h])=>[x,y,...tint(lab('#'+h),T)]);
  const edge=[]; for (let i=2,x=v.s[0],y=v.s[1];i<v.s.length;i+=6) { const q=v.s.slice(i,i+6);
    for (let j=0;j<14;j++) { const t=j/14,u=1-t; edge.push([u*u*u*x+3*u*u*t*q[0]+3*u*t*t*q[2]+t*t*t*q[4],u*u*u*y+3*u*u*t*q[1]+3*u*t*t*q[3]+t*t*t*q[5]]); } x=q[4]; y=q[5]; }
  const inside=(x,y)=>{ let r=false; for (let i=0,j=edge.length-1;i<edge.length;j=i++) { const [a,b]=edge[i],[c,d]=edge[j]; if (b>y!==d>y && x<(c-a)*(y-b)/(d-b)+a) r=!r; } return r; };
  const cv=document.createElement('canvas'); cv.width=cv.height=N; const g=cv.getContext('2d'), im=g.createImageData(N,N), k=1/(2*v.sigma*v.sigma);
  const [r0,r1]=v.rims||['#FFE08E','#FFC27C'], rimTop=tint(lab(r0),T), rimLow=tint(lab(r1),T);
  for (let j=0;j<N;j++) for (let i=0;i<N;i++) {
    const x=X0+(i+.5)*W/N, y=Y0+(j+.5)*W/N; let w=1e-30, L=0, A=0, B=0;
    // Far from every point the exponent would vanish, so it is measured from the nearest one.
    let near=1e9; for (const q of pts) { const d=(q[0]-x)**2+(q[1]-y)**2; if (d<near) near=d; }
    for (const q of pts) { const e=Math.exp(-(((q[0]-x)**2+(q[1]-y)**2)-near)*k); w+=e; L+=e*q[2]; A+=e*q[3]; B+=e*q[4]; }
    let d2=1e9; for (let n=0,m=edge.length-1;n<edge.length;m=n++) { const [a,b]=edge[m], ux=edge[n][0]-a, uy=edge[n][1]-b, t=Math.max(0,Math.min(1,((x-a)*ux+(y-b)*uy)/(ux*ux+uy*uy||1))), e=(x-a-ux*t)**2+(y-b-uy*t)**2; if (e<d2) d2=e; }
    const d=inside(x,y)?Math.sqrt(d2):0, low=smooth(...(v.low||[330,800]),y);
    let r=.6*Math.exp(-((d/9/k0)**1.2))+mix(.12,.36,low)*Math.exp(-((d/30/k0)**1.5));
    for (const [a,b] of v.gap) r*=1-.75*Math.exp(-((x-a)**2+(y-b)**2)/3200);
    const out=rgb([0,1,2].map(c=>mix([L,A,B][c]/w,mix(rimTop[c],rimLow[c],low),Math.min(.9,r)))), o=(j*N+i)*4;
    // A grain of half a step hides the eight-bit bands.
    const n=v.plain?0:((i*73^j*151)*2654435761>>>0)/4294967296-.5; im.data[o]=out[0]+n+.5; im.data[o+1]=out[1]+n+.5; im.data[o+2]=out[2]+n+.5; im.data[o+3]=255;
  }
  g.putImageData(im,0,0); SKIN.set(key,cv); return cv;
}
// Moods melt into each other here, before the skin is laid: laying two would show every band twice.
let POT;
function mixed(view, p) {
  const on=['bright','alarm','dim','blue'].filter(m=>p[m]>.004); if (!on.length) return skin(view,'normal');
  if (!POT) { POT=document.createElement('canvas'); POT.width=POT.height=N; }
  const g=POT.getContext('2d'); g.globalAlpha=1; g.drawImage(skin(view,'normal'),0,0);
  for (const m of on) { g.globalAlpha=Math.min(1,p[m]); g.drawImage(skin(view,m),0,0); }
  return POT;
}
// Lays a skin over the bent body in cells, each one slanted to meet its neighbours; only the side flames need columns.
const COLS = [X0,250,300,350,400,600,650,700,750,X0+W], WHOLE = [X0,X0+W];
function lay(c, p, cv, rows=30) {
  const free=Math.abs(p.flick)+Math.abs(p.ear)>.002, u=N/W, o=1.5;
  c.imageSmoothingEnabled=true; c.imageSmoothingQuality='high';
  for (let i=0;i<rows;i++) { const y0=Y0+i*W/rows, y1=y0+W/rows, cols=free&&y0<BY-.36*H?COLS:WHOLE;
    for (let j=0;j+1<cols.length;j++) { const x0=cols[j], x1=cols[j+1], a=bend(x0,y0,p), b=bend(x1,y0,p), d=bend(x0,y1,p), sw=(x1-x0)*u, sh=(y1-y0)*u;
      const sx=(x0-X0)*u, sy=(y0-Y0)*u, l=Math.min(o,sx), k=Math.min(o,sy), r=Math.min(o,N-sx-sw), m=Math.min(o,N-sy-sh);
      c.save(); c.transform((b[0]-a[0])/sw,(b[1]-a[1])/sw,(d[0]-a[0])/sh,(d[1]-a[1])/sh,a[0],a[1]);
      c.drawImage(cv,sx-l,sy-k,sw+l+r,sh+k+m,-l,-k,sw+l+r,sh+k+m); c.restore(); } }
}
// Eyes: every form is the same 120 points, left, over the top, right, under, so any form turns into any other.
// curve() walks along a drawn outline in pixels; grown() widens it by a radius, which rounds every tip, and deals the points out evenly between left, top, right and bottom.
const curve = q => { const o=[]; for (let i=2,x=q[0],y=q[1];i<q.length;i+=6) { for (let j=0;j<200;j++) { const t=j/200,u=1-t; o.push([54*(u*u*u*x+3*u*u*t*q[i]+3*u*t*t*q[i+2]+t*t*t*q[i+4]),82*(u*u*u*y+3*u*u*t*q[i+1]+3*u*t*t*q[i+3]+t*t*t*q[i+5])]); } x=q[i+4]; y=q[i+5]; } return o; };
function grown(line, tip) {
  const n=line.length, out=[]; line.forEach(([x,y],i)=>{ const q=line[(i+1)%n], o=line[(i+n-1)%n], a=Math.atan2(y-o[1],x-o[0]); let d=Math.atan2(q[1]-y,q[0]-x)-a; while (d>Math.PI) d-=2*Math.PI; while (d<-Math.PI) d+=2*Math.PI;
    const k=Math.max(1,Math.ceil(Math.abs(d)/.05)); for (let j=0;j<=k;j++) { const u=a+d*j/k-Math.PI/2; out.push([x+tip*Math.cos(u),y+tip*Math.sin(u)]); } });
  const best=f=>out.reduce((m,q,i)=>f(q)<f(out[m])?i:m,0), mid=s=>best(([x,y])=>Math.abs(x)>1.5?1e6:s*y), at=[best(q=>q[0]),mid(1),best(q=>-q[0]),mid(-1)], N2=out.length, pts=[];
  at.forEach((from,s)=>{ let to=at[(s+1)%4]; if (to<=from) to+=N2; const run=[]; for (let i=from;i<=to;i++) run.push(out[i%N2]); const len=[0]; for (let i=1;i<run.length;i++) len.push(len[i-1]+Math.hypot(run[i][0]-run[i-1][0],run[i][1]-run[i-1][1]));
    for (let i=0,j=1;i<30;i++) { const w=len[len.length-1]*i/30; while (len[j]<w) j++; const f=(w-len[j-1])/(len[j]-len[j-1]||1); pts.push([mix(run[j-1][0],run[j][0],f)/54,mix(run[j-1][1],run[j][1],f)/82]); } });
  return pts;
}
const OPEN = Array.from({length:120},(_,i)=>[-Math.cos(i*Math.PI/60),-Math.sin(i*Math.PI/60)]);
const HAPPY = grown(curve([-1.2,.34, -1.12,-.36,-.6,-.68,0,-.68, .6,-.68,1.12,-.36,1.2,.34, .92,.30,.62,-.12,0,-.12, -.62,-.12,-.92,.30,-1.2,.34]),7);
const SLEEP = grown(curve([-1.16,-.12, -.78,.13,-.45,.21,0,.21, .45,.21,.78,.13,1.16,-.12, .98,.28,.55,.47,0,.47, -.55,.47,-.98,.28,-1.16,-.12]),7);
// The brand's star: four points with hollow sides, here plumper. hollow: how far the sides bend in, 1 straight and 0 to the middle.
const sparkle = (rx, ry, hollow, tip) => { const o=[], p=[[-rx,0],[0,-ry],[rx,0],[0,ry]]; p.forEach((a,s)=>{ const b=p[(s+1)%4], m=[(a[0]+b[0])*hollow,(a[1]+b[1])*hollow]; for (let j=0;j<200;j++) { const t=j/200,u=1-t; o.push([u*u*a[0]+2*u*t*m[0]+t*t*b[0],u*u*a[1]+2*u*t*m[1]+t*t*b[1]]); } }); return grown(o,tip); };
const STAR = sparkle(68,82,.27,12);
// The little stars it throws are the same shape.
const SPARK = sparkle(80,86,.13,9).flatMap(([x,y])=>[x*54,y*82]);
const forms = (p,side) => { const happy=Math.min(1,p.happy+(side>0?p.wink:0)); return { happy, star:p.star, sleep:p.sleep, open:Math.max(0,1-happy-p.star-p.sleep) }; };
function eye(p, cx, cy, rx, ry, tilt, side) {
  const w=forms(p,side), size=p.eye*mix(1,.17,smooth(0,.5,p.spiral)), [fx,fy]=bend(cx,cy,p), o=[], a=((tilt+p.brow*side)*(1-w.happy-w.star)+tilt*w.happy+p.spin*side*w.star)*Math.PI/180;
  const X=rx*size*(1+.3*p.round), Y=ry*size*(1+.04*p.round), slope=Math.tan(p.slant*Math.PI/180), on=w.open*Math.min(1,p.cut*8);
  for (let i=0;i<120;i++) {
    const at=n=>w.open*OPEN[i][n]+w.happy*HAPPY[i][n]+w.star*STAR[i][n]+w.sleep*SLEEP[i][n];
    const x=at(0)*X; let y=at(1)*Y;
    // The lid: a slanted line that cuts the top of the open eye, with a soft corner. Positive slant: the inner end is down.
    if (on>0) { const l=Y*(2*p.cut-1)-side*x*slope-.13*X*(1-2*(x/X)**2); y=mix(y,(y+l+Math.sqrt((y-l)**2+520))/2,on); }
    y*=mix(1,p.lid,w.open);
    o.push(fx+x*Math.cos(a)-y*Math.sin(a)+p.lookX*30+side*6*(p.star+p.round+p.spiral), fy+x*Math.sin(a)+y*Math.cos(a)+p.lookY*22);
  }
  return o;
}
function loop(c, o) { const n=o.length, at=i=>[(o[i%n]+o[(i+2)%n])/2,(o[(i+1)%n]+o[(i+3)%n])/2]; c.beginPath(); c.moveTo(...at(0)); for (let i=2;i<=n;i+=2) c.quadraticCurveTo(o[i%n],o[(i+1)%n],...at(i)); c.closePath(); }

function mascot(c, p, view='depan') {
  V = VIEWS[view];
  c.save(); path(c,bent(V.s,p)); c.save(); c.clip();
  lay(c,p,mixed(view,p));
  c.restore();
  for (const e of V.eyes) hole(c,p,e);
  c.restore();
}
// An eye is a hole. Everything that lights it is taken from its own outline, so it holds for a round eye, a slit, a smile and a star alike.
function hole(c, p, [cx,cy,rx,ry,tilt,side]) {
  if (p.spiral>.5) return swirl(c,p,cx,cy,side,smooth(.5,1,p.spiral));
  const e = eye(p,cx,cy,rx,ry,tilt,side), xs=e.filter((_,i)=>!(i%2)), ys=e.filter((_,i)=>i%2);
  const x0=Math.min(...xs), x1=Math.max(...xs), y0=Math.min(...ys), y1=Math.max(...ys), w=forms(p,side);
  let area=0; for (let i=0;i<e.length;i+=2) { const j=(i+2)%e.length; area+=(e[i]*e[j+1]-e[j]*e[i+1])/2; }
  const thick=Math.min(1,Math.abs(area)/(x1-x0)/100);
  // The ledge under it catches the light: the same outline, a few times, each a little lower.
  for (let i=5;i>0;i--) { c.save(); c.translate(0,i*mix(.55,1.9,thick)); loop(c,e); c.fillStyle=col('#FFD0A4',.13); c.fill(); c.restore(); }
  loop(c,e); const edge=c.createLinearGradient(0,y0,0,y1); const ring=V.ring??1; edge.addColorStop(0,col('#FFC48C',.12*ring)); edge.addColorStop(.5,col('#FFC48C',.35*ring)); edge.addColorStop(1,col('#FFD9B4',.95));
  c.strokeStyle=edge; c.lineWidth=5; c.lineJoin='round'; c.stroke(); c.fillStyle='#160706'; c.fill();
  // Its floor glows along the lower lip. In the box of the eye: rings around a point above it, or below it for a smile, whose lower lip bends the other way.
  const glow=(a,cy2,sx,from,to)=>{ if (a<.01) return; c.save(); loop(c,e); c.clip(); c.translate((x0+x1)/2,(y0+y1)/2); c.scale((x1-x0)/2/sx,(y1-y0)/2); const R=Math.max(from,to), g=c.createRadialGradient(0,cy2,0,0,cy2,R), up=to>from;
    for (let i=0;i<=16;i++) { const s=i/16*R; g.addColorStop(i/16,col('#5E1A11',a*(up?smooth(from,to,s):1-smooth(to,from,s)))); } c.fillStyle=g; c.fillRect(-4,-4,8,8); c.restore(); };
  glow(.95*w.open,-.7,1,.55,1.65); glow(.95*w.star,-.7,1,.35,1.65); glow(.9*w.happy,1.25,1,1.75,1.0); glow(.9*w.sleep,-1,1.25,1.2,2.0);
}
// Dizzy: a groove that winds outwards, cut into the flame like the eyes are.
function swirl(c, p, cx, cy, side, grow) {
  const [fx,fy]=bend(cx,cy,p), R=SW.r*p.eye, w=SW.w*p.eye;
  c.save(); c.translate(fx+side*6+p.lookX*30,fy+p.lookY*22); c.lineCap=c.lineJoin='round';
  const line=(dy,width,style)=>{ c.beginPath(); for (let i=0;i<=80;i++) { const s=i/80*grow, a=side*(s*Math.PI*2*SW.n+p.spin*Math.PI/180)+(side<0?Math.PI:0), r=R*(.02+.98*s**.92); c.lineTo(r*Math.cos(a),r*1.12*Math.sin(a)+dy); } c.lineWidth=width; c.strokeStyle=style; c.stroke(); };
  for (let i=4;i>0;i--) line(i*1.5,w+1,col('#FFD0A4',.2)); const g=c.createLinearGradient(0,-R,0,R*1.2); g.addColorStop(0,'#160706'); g.addColorStop(.45,'#1E0907'); g.addColorStop(1,'#4A130D'); line(0,w,g); c.restore();
}
const SW = {r:68,w:22,n:1.55};
// The light around the flame, for dark grounds only.
function halo(c, p={...REST}, a=1) {
  const [x,y]=bend(V.bx,560,p), g=c.createRadialGradient(x,y,0,x,y,520);
  for (let i=0;i<=20;i++) { const s=i/20; g.addColorStop(s,col('#FF7A2A',.62*a*(Math.cos(Math.PI*s)+1)**1.4/2.64)); }
  c.fillStyle=g; c.fillRect(x-520,y-520,1040,1040);
}
function little(c, x, y, r, turn, a, h='#FFB52E') {
  c.save(); c.globalAlpha*=a; c.translate(x,y); c.rotate(turn); c.scale(r/80,r/80); loop(c,SPARK);
  const g=c.createLinearGradient(-60,-80,50,80); g.addColorStop(0,mixHex('#FFF0A8',h,.35)); g.addColorStop(1,h); c.fillStyle=g; c.fill(); c.restore();
}
const mixHex = (a,b,t) => { const p=lab(a), q=lab(b), o=rgb(p.map((v,i)=>mix(v,q[i],t))); return '#'+o.map(v=>Math.round(v).toString(16).padStart(2,'0')).join(''); };
function around(c, p, front) {
  const [tx,ty]=bend(540,200,p);
  if (p.orbit>.01) for (let i=0;i<3;i++) { const a=p.time*2+i*Math.PI*2/3, s=Math.sin(a); if (s>0===front) little(c,tx-20+265*Math.cos(a),ty+20+58*s,38+8*s,a*.7,p.orbit*(front?1:.75)); }
  if (p.burst>=0&&p.burst<1.15&&!front) for (let i=0;i<11;i++) { const u=p.burst/1.15, a=(-172+i*16.4)*Math.PI/180, far=(300+(i*37%5)*34)*(1-(1-u)**3); little(c,500+far*Math.cos(a)*1.15,470+far*Math.sin(a)+210*u*u,(i%3?30:42)*smooth(0,.15,u),i+u*3,1-smooth(.6,1,u),i%2?'#FF8A3D':'#FFB52E'); }
  if (p.z>.01&&front) for (let i=0;i<2;i++) { const u=(p.time/4+i/2)%1, r=mix(15,36,u), x=tx+110+95*u+14*Math.sin(u*8), y=ty+20-250*u;
    c.save(); c.globalAlpha*=p.z*smooth(0,.18,u)*(1-smooth(.7,1,u)); c.translate(x,y); c.rotate(.12*Math.sin(u*7)); c.beginPath(); c.moveTo(-r*.8,-r); c.lineTo(r*.8,-r); c.lineTo(-r*.8,r); c.lineTo(r*.8,r);
    c.lineWidth=r*.46; c.lineCap=c.lineJoin='round'; c.strokeStyle='#F0935A'; c.stroke(); c.restore(); }
}
// The whole picture of one moment.
function scene(c, {p,x,y}, view='depan') { V=VIEWS[view]; around(c,p,false); c.save(); c.translate(x,y); mascot(c,p,view); c.restore(); around(c,p,true); }
const REST = {stretch:0,lean:0,tip:0,droop:0,puff:0,wave:0,phase:0,rise:0,flick:0,ear:0,lid:1,cut:0,slant:0,happy:0,wink:0,star:0,sleep:0,spiral:0,round:0,eye:1,brow:0,lookX:0,lookY:0,bright:0,alarm:0,dim:0,blue:0,orbit:0,z:0,spin:0,time:0,burst:-1};
// What a mood sets. hz = ripple speed, breath = depth and seconds, shake = pixels, rock = side to side, hops = leaps on entering, core = its name in the apps.
const MOODS = {
  biasa:     {core:'neutral',wave:.018,hz:.42,flick:.014,breath:.022,every:3.8,glance:1},
  senang:    {core:'happy',wave:.026,hz:.95,flick:.024,breath:.026,every:1.9,happy:1,bright:.8,stretch:.02,puff:.05,hops:[1]},
  bangga:    {core:'proud',wave:.012,hz:.4,flick:.01,breath:.026,every:4.6,happy:1,bright:.45,stretch:.085,puff:-.05,lean:-.014,ear:.35,lookY:-.75},
  kedip:     {core:'wink',wave:.02,hz:.6,flick:.018,breath:.022,every:3.4,wink:1,bright:.35,lean:.045,stretch:.015,ear:.25,hops:[.3]},
  merayakan: {core:'celebrate',wave:.03,hz:1.2,flick:.03,breath:.026,every:1.6,star:1,bright:1,stretch:.045,puff:.05,ear:.6,hops:[1,.5],stars:1},
  sibuk:     {core:'busy',wave:.03,hz:1.9,flick:.03,breath:.016,every:1.7,bright:.3,lean:.085,tip:.03,stretch:-.015,cut:.1,slant:5,eye:.94,scan:1,lookY:.1},
  siaga:     {core:'keen',wave:.016,hz:.9,flick:.014,breath:.018,every:2.6,alarm:.3,stretch:.05,puff:-.01,ear:.9,cut:.17,slant:9,eye:1.04,lookY:.15,often:1},
  cemas:     {core:'worried',wave:.016,hz:1.9,flick:.02,breath:.012,every:1.0,alarm:1,eye:.74,shake:4,stretch:-.03,brow:9,lookY:-.2},
  kaget:     {core:'surprised',wave:.014,hz:1.1,flick:.012,breath:.014,every:2.2,bright:.35,stretch:.075,puff:.02,ear:1.15,round:1,eye:1.06,lookY:-.3,hops:[.55]},
  sedih:     {core:'sad',wave:.008,hz:.22,flick:.004,breath:.022,every:5.2,blue:.85,stretch:-.055,puff:-.04,droop:.1,ear:-.55,cut:.24,slant:-16,eye:1.05,lookY:.7},
  mengantuk: {core:'stale',wave:.012,hz:.2,flick:.006,breath:.034,every:5.6,dim:.9,lid:.24,brow:9,droop:.11,stretch:-.07,puff:-.05,lookY:.6},
  tidur:     {core:'sleepy',wave:.008,hz:.16,flick:.003,breath:.046,every:5.8,dim:.5,sleep:1,stretch:-.09,puff:.02,droop:.085,ear:-.35,lookY:.35,z:1},
  pusing:    {core:'dizzy',wave:.034,hz:.8,flick:.02,breath:.018,every:3,dim:.35,spiral:1,stretch:-.03,droop:.03,ear:-.35,rock:.055,orbit:1,turn:150},
};
const EASED = ['wave','flick','lid','cut','slant','happy','wink','star','sleep','spiral','round','eye','brow','lookX','lookY','bright','alarm','dim','blue','orbit','z','hz','breath','shake','rock'];
// The body is a firm spring; the tips are loose ones, so they arrive late and swing past.
const SPRUNG = {stretch:[3.3,.62],lean:[2.6,.5],puff:[3,.6],tip:[1.5,.4],droop:[1.7,.42],ear:[2.1,.4]};
class Mascot3D {
  constructor(m='biasa'){ this.v={}; this.now={...REST,hz:.42,breath:.022,shake:0,rock:0}; this.t=0; this.phase=0; this.bp=0; this.turn=0; this.hops=[]; this.burst=-9; this.blink=2; this.set(m,false); Object.assign(this.now,this.goal); }
  set(m,play=true){ this.mood=m; this.goal={...REST,hz:.4,breath:.02,shake:0,rock:0,...MOODS[m]}; if(play){ this.leap(this.goal.hops||[]); if(this.goal.stars) this.burst=this.t+.2; } }
  leap(list){ let at=this.t; this.hops=list.map(k=>{ const h=[at,k]; at+=.16+.46*Math.sqrt(k)+.1; return h; }); }
  tap(){ this.leap([1]); }
  step(dt){
    this.t+=dt; const e=1-Math.exp(-dt*11), n=this.now, g=this.goal;
    EASED.forEach(k=>{ n[k]+=(g[k]-n[k])*e; });
    for (const k in SPRUNG) { const [hz,z]=SPRUNG[k], w=2*Math.PI*hz, s=Math.max(1,Math.ceil(dt/.008)); for (let i=0;i<s;i++) { this.v[k]=(this.v[k]||0)+(w*w*(g[k]-n[k])-2*z*w*(this.v[k]||0))*dt/s; n[k]+=this.v[k]*dt/s; } }
    this.phase+=dt*n.hz; this.bp+=dt/(g.every||4); this.turn+=dt*(g.turn||0);
    if (this.t>this.blink+.2) this.blink=this.t+(this.n=((this.n||0)+1)%3,[3.1,4.6,.35][this.n])*(g.often?.55:1);
    const p={...n,phase:this.phase,time:this.t,spin:this.turn,burst:this.t-this.burst}; const b=Math.sin(2*Math.PI*this.bp);
    p.rise=n.breath*b; p.tip+=.022*Math.sin(2*Math.PI*this.phase*.5);
    // Celebrating, the stars only sway; dizzy, the thread goes round and round.
    if (n.star>.01) p.spin=9*Math.sin(this.t*3.2);
    p.lean+=n.rock*Math.sin(this.t*2.4); p.tip+=n.rock*.8*Math.sin(this.t*2.4-1);
    if (g.scan) p.lookX+=.85*Math.sin(this.t*2.6);
    if (g.glance) { const q=this.t%9; p.lookX+=.7*(smooth(3.4,3.6,q)-smooth(4.6,4.8,q))-.6*(smooth(7,7.2,q)-smooth(7.9,8.1,q)); }
    if (g.happy) p.lookY+=.16*b;
    const bl=this.t-this.blink; if(bl>=0&&bl<.2) p.lid*=1-.94*Math.sin(Math.PI*bl/.2);
    let x=n.shake*Math.sin(this.t*47), y=0;
    // Crouch, leap, land, settle: the tip always arrives late.
    this.hops.forEach(([at,k],i)=>{ const h=this.t-at, air=.46*Math.sqrt(k), next=this.hops[i+1]; if (h<0||h>=1.5||(next&&this.t>=next[0])) return;
      if (h<.16) p.stretch-=.15*k*smooth(0,.16,h);
      else if (h<.16+air) { const u=(h-.16)/air; y=-125*k*4*u*(1-u); p.stretch+=k*mix(-.15,.13,smooth(0,.22,u))*(1-smooth(.6,1,u)*.4); p.droop+=.06*k*Math.sin(Math.PI*2*u-Math.PI*.6); }
      else { const u=h-.16-air, d=k*Math.exp(-6.5*u); p.stretch-=.17*d*Math.cos(17*u); p.tip+=.05*d*Math.sin(15*u); p.droop+=.09*d*Math.cos(13*u-.7); } });
    return {p,x,y};
  }
}
if (typeof module!=='undefined') module.exports={VIEWS,mascot,scene,Mascot3D,REST,MOODS};
