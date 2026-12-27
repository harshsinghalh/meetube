package com.newtube.mobile.ui.vision;

import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;

public class MeeVisionTest {
    private static Cube read(String s)throws Exception{return Cube.read(new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8)));}
    private static String identity(){
        StringBuilder s=new StringBuilder("TITLE \"My test\"\n# Red fastest\nLUT_3D_SIZE 2\n");
        for(int z=0;z<2;z++)for(int y=0;y<2;y++)for(int x=0;x<2;x++)s.append(x+" "+y+" "+z+"\n");
        return s.toString();
    }
    @Test public void domainAndRoundTrip()throws Exception{
        Cube c=read("DOMAIN_MIN -1 -1 -1\nDOMAIN_MAX 1 1 1\n"+identity());
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        c.write(out);Cube round=Cube.read(new ByteArrayInputStream(out.toByteArray()));
        float[] p=new float[3];
        round.sample(0,-.5f,1,p);assertArrayEquals(new float[]{.5f,.25f,1},p,.000001f);
    }
    @Test public void malformedFiles()throws Exception{
        String ok=identity();
        for(String bad:new String[]{"",ok+"1 2 3\n",ok.substring(0,ok.length()-4),
            "DOMAIN_MAX 1 1 0\n"+ok,ok.replace("0 0 0","NaN 0 0"),ok.replace("0 0 0","0 1e999 0"),
            ok.replace("0 0 0","0 0 Infinity"),"DOMAIN_MIN 0 0 0\nDOMAIN_MIN 0 0 0\n"+ok,
            "LUT_1D_SIZE 4","LUT_3D_SIZE 66","LUT_3D_SIZE 1","LUT_3D_SIZE 4294967297","#".repeat(2049)})
            assertThrows(IOException.class,()->read(bad));
        Random r=new Random(110);
        for(int i=0;i<2000;i++){
            byte[] junk=new byte[20+r.nextInt(180)];r.nextBytes(junk);
            assertThrows(IOException.class,()->Cube.read(new ByteArrayInputStream(junk)));
        }
    }
    @Test public void identityIncludesAlpha()throws Exception{
        Look l=new Look();l.enabled=true;l.strength=100;
        Random r=new Random(995);
        float[] p=new float[3];
        for(int n:new int[]{17,33,65}){
            Cube c=l.compile(n,read(identity()),null);
            for(int i=0;i<30000;i++){int color=r.nextInt();assertEquals(color,c.pixel(color,p));}
        }
        l.apply(31);l.strength=0;assertEquals(0,l.spatial(),0);assertEquals(0xffe2592f,l.compile(17,null,null).pixel(0xffe2592f,p));
    }
    @Test public void transferAndProfiles(){
        for(int i=0;i<=255;i++)assertEquals(i/255.,Look.encode(Look.linear(i/255.)),1e-6);
        HashSet<Integer> signatures=new HashSet<>();
        for(int i=0;i<Look.NAMES.length;i++){
            Look l=new Look();l.apply(i);
            assertEquals(l.encode(),Look.decode(l.encode()).encode());
            Cube c=l.compile(17,null,null);float[] p=new float[3];int sum=0;
            for(int v=0;v<256;v++){
                int result=c.pixel(0xff000000|v<<16|v/2<<8|255-v,p);sum=31*sum+result;
                for(float f:p)assertTrue(Float.isFinite(f)&&f>=0&&f<=1);
            }
            if(i>0)assertTrue(Look.NAMES[i],signatures.add(sum));
        }
        assertThrows(IllegalArgumentException.class,()->Look.decode(new Look().encode().replace(",82,",",101,")));
        assertThrows(IllegalArgumentException.class,()->Look.decode("9,0,0"));
        assertThrows(IllegalArgumentException.class,()->Look.decode(new Look().encode().replace(",,",",../../x,")));
    }
    private static Scene ramp(int bias){
        int[] a=new int[256];for(int i=0;i<256;i++){int k=Math.min(255,i+bias);a[i]=0xff000000|k*0x10101;}
        return Scene.measure(a);
    }
    @Test public void referenceToneIsMonotone(){
        Scene dark=ramp(0),light=ramp(32);
        Scene.Match match=new Scene.Match(light,dark,1);
        assertTrue(match.confidence>.5);
        double last=-1;
        for(int i=0;i<=1000;i++){
            double[] p={i/1000.,0,0};match.apply(p,0);assertTrue(p[0]>=last);last=p[0];
            if(i==500)assertTrue(p[0]>.5);
        }
        assertEquals(dark.tone[2],Scene.aggregate(Arrays.asList(dark,dark,light)).tone[2],1e-8);
    }
    @Test public void motionAndSessionIsolation(){
        Scene neutral=ramp(0),ocean=ramp(0);ocean.blue=.93;ocean.chroma[1]=.15;
        Scene.Adaptive first=new Scene.Adaptive(),second=new Scene.Adaptive();
        Look original=new Look();
        Look into=first.choose(ocean,original,1000);
        assertNotEquals(0,into.v[2]);assertNull(first.choose(ocean,original,1400));
        assertEquals(0,first.choose(neutral,original,1450).v[2]);
        assertNull(second.previous);assertEquals(0,original.v[2]);
        for(int i=1;i<=10000;i++)first.choose(i%7==0?ocean:neutral,original,1600+i*1000L);
    }
}
