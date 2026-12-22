// The native controls keep their semantics. This transparent layer draws the original
// Sakuga moves at their bounds. Nothing in this document can control the player.
// Older Android WebViews lack Canvas roundRect. Sakuga uses one scalar corner radius.
// Draw the same path with tangent arcs without changing the animation or touching the core.
if (!CanvasRenderingContext2D.prototype.roundRect) {
    CanvasRenderingContext2D.prototype.roundRect = function (x, y, w, h, radius = 0) {
        const r = Math.min(Math.max(0, radius), Math.abs(w) / 2, Math.abs(h) / 2);
        if (!r) return this.rect(x, y, w, h);
        const dx = Math.sign(w) * r;
        this.moveTo(x + dx, y);
        this.arcTo(x + w, y, x + w, y + h, r);
        this.arcTo(x + w, y + h, x, y + h, r);
        this.arcTo(x, y + h, x, y, r);
        this.arcTo(x, y, x + w, y, r);
        this.closePath();
        this.moveTo(x, y);
    };
}
const {configure, moves, sfx} = Sakuga;
configure({fonts:'system', sound:false, maxParticles:80, maxWords:3, adaptive:true});
Sakuga.loadFaces();
const anchor = document.getElementById('anchor');
const words = {
    play:['BOOM!', 'impact'], seek:['WHOOSH!', 'swish'], like:['POP!', 'pop'],
    dislike:['GLOOM', 'hush'], subscribe:['TA-DA!', 'shine'], skip:['DASH!', 'swish'],
    lock:['CLICK!', 'click'], fullscreen:['TA-DA!', 'shine'], audio:['♪', 'pop'],
    speed:['DASH!', 'swish'], quality:['GLOW', 'shine'], download:['THUD!', 'impact'],
    captions:['AHA!', 'click'], menu:['POOF', 'pop']
};
window.react = (key, fx, lettering, x, y, w, h, direction) => {
    if (!words[key]) return;
    configure({lettering});
    Object.assign(anchor.style, {left:(x-w/2)+'px', top:(y-h/2)+'px', width:w+'px', height:h+'px'});
    const [word, voice] = words[key];
    if (!fx) {
        if (lettering) sfx(word,{voice,x,y:y-h/2-20,size:23,hold:410});
        return;
    }
    const opts = {word:lettering ? word : '', voice, size:23, scale:.58};
    switch (key) {
        case 'play': moves.impact(anchor, opts); break;
        case 'like': moves.shower(x,y,'heart',8); moves.bloom(anchor, opts); break;
        case 'dislike': moves.gloom(anchor, opts); break;
        case 'subscribe': moves.celebrate(anchor, opts); break;
        case 'seek':
            moves.streak(x,y,direction > 0 ? Math.PI : 0,55,6);
            moves.dust(x,y,9,22);
            if (lettering) sfx(word,{voice,x,y:y-44,size:22,hold:300});
            break;
        case 'skip': case 'speed': moves.dash(anchor,{...opts,angle:direction>0 ? 0:Math.PI}); break;
        case 'fullscreen': moves.reveal(anchor,opts); break;
        case 'audio': moves.sing(anchor,opts); break;
        case 'quality': moves.bloom(anchor,opts); break;
        case 'download': moves.stomp(x,y,opts); break;
        case 'captions': case 'lock': moves.notice(anchor,opts); break;
        default: moves.vanish(anchor,opts);
    }
};
