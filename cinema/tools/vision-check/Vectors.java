package com.newtube.mobile.ui.vision;
import java.nio.file.*;
import java.util.*;
import java.nio.*;
public class Vectors {
    public static void main(String[] args)throws Exception{
        Path out=Paths.get(args[0]);Files.createDirectories(out);
        Files.writeString(out.resolve("grade.vert"),VisionEffect.VERTEX);
        Files.writeString(out.resolve("grade.frag"),VisionEffect.FRAGMENT);
        byte[] chart=new byte[256*128*4];Random r=new Random(289);
        r.nextBytes(chart);
        for(int i=0;i<chart.length;i+=4){
            if(i<8192)Arrays.fill(chart,i,i+3,(byte)((i/4)%256));
            chart[i+3]=(byte)255;
        }
        Files.write(out.resolve("input"),chart);
        Look look=new Look();
        Cube imported=null;
        if(args.length==2){
            Path source=Paths.get(args[1]);
            try(var in=Files.newInputStream(source)){imported=Cube.read(in);}
            look.enabled=true;
            look.strength=100;
            System.out.println("Custom LUT: "+source.getFileName()+" size "+imported.n);
        }else look.apply(1);
        for(int n:new int[]{17,33,65}){
            long before=System.nanoTime();
            Cube table=look.compile(n,imported,null);
            VisionEffect.Frame frame=new VisionEffect.Frame(table,0);
            System.out.printf(Locale.US,"%d atlas %dx%d single cold compile + pack %.1f ms%n",n,frame.w,frame.h,(System.nanoTime()-before)/1e6);
            byte[] data=new byte[frame.pixels.remaining()];
            frame.pixels.get(data);
            Files.write(out.resolve("atlas"+n),data);
            float[] tmp=new float[3];byte[] gold=chart.clone();
            for(int j=0;j<chart.length;j+=4){
                table.sample((chart[j]&255)/255f,(chart[j+1]&255)/255f,(chart[j+2]&255)/255f,tmp);
                for(int i=0;i<3;i++)gold[j+i]=(byte)Math.round(tmp[i]*255);
            }
            Files.write(out.resolve("gold"+n),gold);
        }
    }
}
