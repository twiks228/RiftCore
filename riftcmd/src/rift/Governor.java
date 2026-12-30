package rift;

import java.util.*;

final class Governor {
    enum Game { SURVIVAL, ANARCHY, SEMI_ANARCHY, BOXPVP, CREATIVE }
    enum Mode { AUTO, VANILLA, QUALITY, BALANCED, PERFORMANCE, EXTREME, CUSTOM }

    final double[] history=new double[120];
    int count,index,level,hot,cool;
    double peak;
    void sample(double ms) {
        if(!Double.isFinite(ms)||ms<0)return;
        history[index]=ms; index=(index+1)%history.length;
        count=Math.min(history.length,count+1);
        peak=Math.max(peak,ms);
        int target=ms>=50?5:ms>=45?4:ms>=40?3:ms>=35?2:ms>=25?1:0;
        hot=target>level?hot+1:0;
        cool=target<level && ms<new int[]{0,25,35,40,45,50}[level]-2?cool+1:0;
        if(hot>=3){level++;hot=0;}
        if(cool>=30){level--;cool=0;}
    }
    double percentile(double p){
        if(count==0)return 0;
        double[] a=Arrays.copyOf(history,count);
        Arrays.sort(a);
        return a[(int)Math.ceil(count*p)-1];
    }
    int workers(int cpu){return Math.max(1,Math.min(4,cpu-1)-level/2);}
    boolean pause(){return level>=2;}
}

