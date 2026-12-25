"""The sounds of "Terkumpul" and "Presensi berhasil", made from nothing: noise through moving filters, and soft bells. No one else's rights in them.

usage: python3 sounds/make.py [beginning of a name …]    (needs ffmpeg; writes the .m4a files for iOS and the .ogg files for Android)

Each cue is a file of its own, started by the moment it belongs to (`CelebrationCue` and `ScanCue` in the core): the picture slows down
when a phone cannot keep up, and one long recording would run ahead of it.
"""
import array, math, pathlib, random, subprocess, sys, tempfile, wave
R=48000; LEN=0; pi2=2*math.pi; LEVEL=.686
HERE=pathlib.Path(__file__).resolve().parent.parent
def smooth(a,b,x):
    t=min(1,max(0,(x-a)/(b-a))); return t*t*(3-2*t)
class Bus:
    def __init__(s): s.l=[0.0]*LEN; s.r=[0.0]*LEN
    def add(s,x,ms,gain=1,pan=lambda t:0):
        i=int(ms*R/1000)
        for k,v in enumerate(x):
            if i+k>=LEN: break
            p=(pan(k/R)+1)*math.pi/4; s.l[i+k]+=v*gain*math.cos(p)*1.414; s.r[i+k]+=v*gain*math.sin(p)*1.414
def rush(secs,freq,loud,q,seed):
    """Wind: noise through a filter whose pitch follows freq(t), as loud as loud(t)."""
    g=random.Random(seed); lo=ba=0.0; lo2=ba2=0.0; o=[]
    for k in range(int(secs*R)):
        t=k/R; f=2*math.sin(math.pi*min(freq(t),7000)/R); n=g.uniform(-1,1)
        lo+=f*ba; hi=n-lo-q*ba; ba+=f*hi
        lo2+=f*ba2; hi2=ba*q-lo2-q*ba2; ba2+=f*hi2       # twice, so it is wind and not hiss
        o.append(ba2*q*loud(t))
    m=max(map(abs,o)); return [v/m for v in o]
def bell(f,secs,soft=.006,bright=1.0,dec=.55):
    o=[]
    for k in range(int(secs*R)):
        t=k/R; a=min(1,t/soft); a=a*a*(3-2*a)
        # a rounded body, a second voice a hair apart, and a little glass only at the start
        v=math.sin(pi2*f*t+.55*bright*math.exp(-t/.09)*math.sin(pi2*f*2*t))+.55*math.sin(pi2*f*1.0025*t)+.16*bright*math.exp(-t/.14)*math.sin(pi2*f*3*t)
        o.append(v*a*math.exp(-t/dec)*min(1,(secs-t)/.05)/1.7)
    return o
def flight(up,peak,fall):
    return (lambda t: 170*(up/170)**smooth(.05,peak,t) if t<peak else up*(fall/up)**smooth(peak,peak+.62,t)), (lambda t: .05*smooth(0,.14,t)+.95*smooth(.12,peak,t)**1.6 if t<peak else math.exp(-(t-peak)/.17)*(1-smooth(.8,1.25,t)))
# Where the mouth of something this small rings: the usual vowels, a third higher.
VOWELS={'m':((330,1.0),(1250,.06),(2900,.02)),'u':((430,1.0),(1050,.32),(3100,.03)),'a':((1150,1.0),(1900,.62),(3700,.16)),'i':((420,1.0),(3000,.34),(4200,.13)),'e':((680,1.0),(2700,.48),(3900,.18))}
def curve(points,t):
    """Glides through (when, value)."""
    for (a,x),(b,y) in zip(points,points[1:]):
        if t<=b: return x+(y-x)*smooth(a,b,t)
    return points[-1][1]
def voice(pitch,mouth,loud,secs,seed,wobble=0.0,breath=.05):
    """Sulo. Every overtone of the pitch is as loud as the mouth lets it through, and the mouth moves."""
    g=random.Random(seed); ph=0.0; o=[]; drift=0.0; air=0.0; gains=[0.0]*13
    def mouth_at(t,f):
        for (a,x),(b,y) in zip(mouth,mouth[1:]):
            if t<=b: k=smooth(a,b,t); break
        else: x=y=mouth[-1][1]; k=0
        v=0
        for (fa,ga),(fb,gb) in zip(VOWELS[x],VOWELS[y]):
            at=fa+(fb-fa)*k; width=.16*at+70; v+=(ga+(gb-ga)*k)/(1+((f-at)/width)**2)
        return v
    for i in range(int(secs*R)):
        t=i/R; drift+=(g.uniform(-1,1)-drift)*.0006
        f=curve(pitch,t)*(1+drift*.5+wobble*smooth(.10,.22,t)*math.sin(pi2*8.2*t)); ph+=pi2*f/R
        if i%96==0: want=[mouth_at(t,f*n)/n**.75 if f*n<9000 else 0 for n in range(1,14)]
        gains=[a+(b-a)*.02 for a,b in zip(gains,want)]; air+=(g.uniform(-1,1)-air)*.45
        o.append((sum(a*math.sin(ph*n) for n,a in enumerate(gains,1))+breath*air)*curve(loud,t)+.45*math.sin(ph)*curve(loud,t))
    m=max(map(abs,o)); return [v/m for v in o]
D=587.33

def whoosh(dry,wet):
    """The files take off: a breath in, then up and past."""
    f,a=flight(1900,.42,380); w=rush(1.25,f,a,.30,3); dry.add(w,0,.62); wet.add(w,0,.30)
    f,a=flight(420,.40,130);  dry.add(rush(1.2,f,a,.8,5),0,.55)            # its weight
    for i in range(5):                                                     # one for each file, crossing over
        f,a=flight(2300+260*i,.34,900); s=-1 if i%2 else 1
        w=rush(.9,f,a,.38,20+i); dry.add(w,25+48*i,.15,lambda t,s=s:s*(.75-1.7*t)); wet.add(w,25+48*i,.10)

def catch(dry,wet):
    """The ticket comes down through the air and is caught by something soft."""
    dry.add(rush(.42,lambda t:1500*(.22)**(t/.4),lambda t:smooth(0,.33,t)**2*(1-smooth(.35,.41,t)),.6,41),0,.20)
    n=int(.34*R); ph=0; puff=[]
    for k in range(n):
        t=k/R; ph+=pi2*(118+150*math.exp(-t/.03))/R; puff.append((math.sin(ph)+.22*math.sin(2*ph))*min(1,t/.005)*math.exp(-t/.07)*(1-smooth(.2,.33,t)))
    dry.add(puff,381,.40); dry.add(rush(.30,lambda t:760*math.exp(-t/.10)+260,lambda t:min(1,t/.008)*math.exp(-t/.055)*(1-smooth(.18,.29,t)),.8,43),381,.22)

def peep(dry,wet):
    """"Mm?" Its eyes come over the edge."""
    b=voice(((0,430),(.05,405),(.17,660)),((0,'m'),(.06,'u'),(.17,'u')),((0,0),(.022,1),(.11,.8),(.18,0)),.19,1); dry.add(b,0,.17); wet.add(b,0,.09)

def jump(dry,wet):
    """"Hup!" A breath, and it is off."""
    b=rush(.09,lambda t:2400,lambda t:math.sin(math.pi*min(1,t/.09)),.9,51); dry.add(b,0,.030)
    b=voice(((0,360),(.05,400),(.20,930)),((0,'u'),(.07,'u'),(.16,'a'),(.21,'u')),((0,0),(.02,.7),(.10,1),(.20,.45),(.235,0)),.24,2,breath=.10); dry.add(b,28,.19); wet.add(b,28,.11)

def land(dry,wet):
    """It lands on the ticket: "uf", and the ticket rings under it, strummed by the weight."""
    b=voice(((0,520),(.10,330)),((0,'u'),(.04,'a'),(.11,'u')),((0,0),(.012,1),(.05,.7),(.12,0)),.125,3,breath=.16); dry.add(b,10,.12); wet.add(b,10,.05)
    ph=0; body=[]
    for k in range(int(.22*R)):
        t=k/R; ph+=pi2*(165+130*math.exp(-t/.022))/R; body.append(math.sin(ph)*min(1,t/.003)*math.exp(-t/.045)*(1-smooth(.14,.21,t)))
    dry.add(body,0,.26)
    for m,at,g,side in ((.5,0,.21,0),(1,9,.25,-.25),(1.4983,47,.21,.25),(2,96,.24,.05)):   # no even steps: a hand would not
        b=bell(D*m,1.9,.004,.7,.46); dry.add(b,at,g,lambda t,p=side:p); wet.add(b,at,g*.65)

def cheer(dry,wet):
    """"Wi-hii!" on its hop of joy, and where it comes down (440) the last word of the tune, with the stars."""
    b=voice(((0,560),(.10,830),(.13,790)),((0,'u'),(.07,'i'),(.13,'i')),((0,0),(.03,1),(.09,.85),(.135,0)),.14,4); dry.add(b,0,.16,lambda t:-.1); wet.add(b,0,.10)
    b=voice(((0,840),(.09,1190),(.20,1120),(.34,930)),((0,'e'),(.05,'i'),(.34,'i')),((0,0),(.03,1),(.16,.8),(.36,0)),.37,5,wobble=.022,breath=.08); dry.add(b,152,.19,lambda t:.1); wet.add(b,152,.14)
    b=bell(D*1.2599,1.2,.012,.4,.30); dry.add(b,4,.10); wet.add(b,4,.10)
    for m,at,g,side in ((1.4983,432,.15,-.3),(2,440,.22,0),(2.5198,452,.13,.3)):
        b=bell(D*m,1.8,.004,.8,.42); dry.add(b,at,g,lambda t,p=side:p); wet.add(b,at,g*.8)
    g=random.Random(12); at=470.0
    for i in range(7):             # they thin out, as the ones in the picture do
        m=(6,5.0397,8,6,7.5510,5.9932,8)[i]; at+=34+i*13+g.uniform(-9,9); side=g.uniform(-.95,.95)
        b=bell(D*m*.5,.6,.002,.2,.10+.012*i); dry.add(b,at,.046*(1-i/9),lambda t,p=side:p); wet.add(b,at,.09*(1-i/9))

def scan_taken(dry,wet):
    """The code is read and comes apart: two small bells upwards, and a little glass."""
    for m,at,g in ((1,0,.17),(1.4983,95,.19)):
        b=bell(D*m,1.0,.010,.35,.26); dry.add(b,at,g); wet.add(b,at,g*.8)
    g=random.Random(7)
    for i in range(5):
        b=bell(D*(4,5.9932,5.0397,8,5.9932)[i]*.5,.5,.004,.1,.12); side=g.uniform(-.8,.8)
        dry.add(b,130+62*i,.030*(1-i/7),lambda t,p=side:p); wet.add(b,130+62*i,.055*(1-i/7))

def scan_lift(dry,wet):
    """Up through the clouds: air, and one warm fifth that swells under it."""
    air=rush(1.75,lambda t:240+1150*smooth(.05,.75,t)-650*smooth(.85,1.6,t),lambda t:smooth(0,.45,t)*(1-smooth(.7,1.7,t)),.75,61); dry.add(air,0,.20); wet.add(air,0,.18)
    for m,side in ((.5,-.2),(.7492,.2),(1,0)):
        o=[]
        for k in range(int(1.8*R)):
            t=k/R; f=D*m*(1-.03*(1-smooth(0,.5,t))); o.append((math.sin(pi2*f*t)+.4*math.sin(pi2*f*1.003*t))*smooth(0,.7,t)*(1-smooth(1.0,1.75,t))/1.4)
        dry.add(o,0,.055,lambda t,p=side:p); wet.add(o,0,.07)

def scan_done(dry,wet):
    """Sulo is on the card: something soft gives, and a warm open chord. Then the badge, with the one note that was missing."""
    def thud(low,drop,dec,secs):
        ph=0; o=[]
        for k in range(int(secs*R)):
            t=k/R; ph+=pi2*(low+drop*math.exp(-t/.025))/R; o.append(math.sin(ph)*min(1,t/.005)*math.exp(-t/dec)*(1-smooth(secs*.6,secs,t)))
        return o
    dry.add(thud(140,95,.06,.26),0,.24)
    for m,at,g,side in ((.5,0,.17,0),(1,26,.19,-.25),(1.4983,62,.17,.25)):
        b=bell(D*m,2.2,.009,.4,.62); dry.add(b,at,g,lambda t,p=side:p); wet.add(b,at,g*.8)
    dry.add(thud(190,70,.035,.16),430,.15)
    for m,g,side in ((2,.17,.1),(2.5198,.11,-.2)):
        b=bell(D*m,1.9,.007,.35,.50); dry.add(b,434,g,lambda t,p=side:p); wet.add(b,434,g)

def room(x,combs,seed):
    o=[0.0]*LEN
    for d,g in combs:
        buf=[0.0]*d; p=0; lp=0.0
        for i,v in enumerate(x):
            y=buf[p]; lp+=.42*(y-lp); buf[p]=v+lp*g; p+=1
            if p==d: p=0
            o[i]+=y*.25
    for d in (556+seed,225+seed):
        buf=[0.0]*d; p=0
        for i in range(LEN):
            y=buf[p]; v=o[i]; buf[p]=v+y*.5; o[i]=y-v*.5; p+=1
            if p==d: p=0
    return o

def write(name,make,secs):
    global LEN
    LEN=int(secs*R); dry,wet=Bus(),Bus(); make(dry,wet)
    left=room(wet.l,((1687,.80),(1931,.78),(2239,.76),(2521,.74)),0); right=room(wet.r,((1713,.80),(1957,.78),(2269,.76),(2549,.74)),23)
    out=array.array('h')
    for i in range(LEN):
        k=32767*LEVEL*min(1,(LEN-i)/(.2*R))
        for a,b in ((dry.l[i],left[i]),(dry.r[i],right[i])): out.append(int(max(-1,min(1,(a+.55*b)*k/32767))*32767))
    with tempfile.TemporaryDirectory() as folder:
        raw=f'{folder}/{name}.wav'; w=wave.open(raw,'wb'); w.setnchannels(2); w.setsampwidth(2); w.setframerate(R); w.writeframes(out.tobytes()); w.close()
        for where,how in ((HERE/'ios/SuloCoba/Sounds'/f'{name}.m4a',('aac','112k')),(HERE/'android/src/main/res/raw'/f'{name}.ogg',('libopus','96k'))):
            subprocess.run(['ffmpeg','-v','error','-y','-i',raw,'-map_metadata','-1','-c:a',how[0],'-b:a',how[1],str(where)],check=True)

CUES=(('sent_whoosh',whoosh,1.75),('sent_catch',catch,.8),('sent_peep',peep,.5),('sent_jump',jump,.75),('sent_land',land,2.3),('sent_cheer',cheer,2.6),
      ('scan_taken',scan_taken,1.5),('scan_lift',scan_lift,2.3),('scan_done',scan_done,2.9))
for cue in CUES:
    if cue[0].startswith(tuple(sys.argv[1:]) or ''): write(*cue)
