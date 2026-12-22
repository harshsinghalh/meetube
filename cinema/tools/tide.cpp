// Deterministic 12-second stress clip. Feed RGB24 stdout to ffmpeg (see cinema/TESTING.md).
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <random>
using namespace std;
const int W=960, H=540;
struct RGB {
    double r,g,b;
    RGB operator*(double f) const { return {r*f,g*f,b*f}; }
    RGB operator+(RGB a) const { return {r+a.r,g+a.g,b+a.b}; }
};
double sat(double x) { return clamp(x,0.,1.); }
RGB mix(RGB a, RGB b, double x) { x=sat(x); return a*(1-x)+b*x; }
double sq(double x) { return x*x; }
double jitter(int n) { unsigned k=(unsigned)n*2654435761u; k^=k>>16; k*=0x85ebca6bu; return (k&65535)/65535.; }
double noise(double x) {
    int i=floor(x); x-=i;
    return jitter(i)*(1-x)+jitter(i+1)*x;
}
RGB pixel[H][W];
unsigned char frame[W*H*3];
int main() {
    for(int n=0;n<360;n++) {
        double t=n/30., phase=t*2*M_PI/12, mixSide=sat(.5+.72*sin(phase));
        for(int x=0;x<W;x++) {
            double u=x/double(W);
            double l=mixSide*(1-u)+(1-mixSide)*u;
            RGB dusk=mix({31,181,255},{255,70,117},l);
            RGB horizon=mix({118,248,226},{255,175,81},l);
            double ribbon=.34+.14*sin(u*6+phase)+.036*sin(12*u+phase*2)+.055*sin(19*u+phase);
            double rays=.6+.2*noise(x*.17+t*3)+.18*sin(95*u+phase*2);
            double ridge[3];
            for (int k=0;k<3;k++) {
                double a=x+k*891+sin(phase)*k*6;
                ridge[k]=.672-(.45+abs(u-.52))*(.29-k*.055)*(.3+noise(a*.005)*.32+
                    noise(a*.013)*.20+noise(a*.053)*.084+noise(a*.13)*.03+noise(a)*.01);
            }
            for(int y=0;y<365;y++) {
                double v=y/540., dx=(x-632)/540., dy=v-.265;
                double dist=sqrt(dx*dx+dy*dy);
                RGB sky=mix({6,11,38},dusk,pow(v*1.47,1.36)*.89+.08);
                sky=mix(sky,horizon,sq(v*1.47)*sq(v*1.47));
                sky=sky+mix({29,251,193},{198,72,248},l)*(rays*exp(-abs(v-ribbon)*(v<ribbon ? 7 : 50)));
                sky=sky+RGB{75,124,145}*(.66*exp(-dist*6)+.95*exp(-abs(dist-.087)*43));
                if(dist<.085) sky=mix(sky,{249,251,240},sat((.085-dist)*500));
                for(int k=0;k<3;k++) if(v>ridge[k]) {
                    sky=mix({9,15,41},dusk,.42-k*.16-(v-ridge[k])*.23);
                    if(v<ridge[k]+.004) sky=sky+horizon*(.12-k*.04);
                }
                pixel[y][x]=sky;
            }
        }
        for(int i=0;i<460;i++) {
            int x=2+jitter(i*9)*954, y=2+jitter(i*9+3)*192;
            double f=(.6+.4*sin(phase*3+i))*(1-y/235.);
            for (int j=-1;j<=1;j++) for(int k=-1;k<=1;k++)
                pixel[y+j][x+k]=pixel[y+j][x+k]+RGB{211,225,255}*(f/(1+4*(j*j+k*k)));
        }
        for(int y=365;y<H;y++) for(int x=0;x<W;x++) {
            double a=(y-365)/175.;
            double wave=noise(y*97.+x/(3+40*a)+phase*3);
            int row=clamp(int(363-a*286+(wave-.5)*(8+a*102)),0,364);
            RGB v=pixel[row][x]*(.76-.38*a);
            double ray=exp(-sq((x-632.)/(6+52*a)))*pow(wave,4.);
            pixel[y][x]=v+RGB{235,250,255}*(ray*2.3)+RGB{24,42,76}*(wave*wave*.68);
        }
        int at=0;
        for (auto &line:pixel) for(auto c:line) {
            if(n>=165 && n<195) swap(c.b,c.r); // two cuts
            if(n>=280 && n<283) c=mix(c,{255,255,255},.86); // short flash
            if(n>=310 && n<325) c=c*.045;
            for(auto v:{c.r,c.g,c.b}) frame[at++]=clamp(v,0.,255.);
        }
        fwrite(frame,1,sizeof(frame),stdout);
    }
}
