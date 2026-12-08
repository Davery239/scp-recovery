import com.daver.scp.world.MountainHeight;
public class Stats { public static void main(String[] a){
 int n=0, steep=0, vert=0; double sum=0;
 for(int x=-250;x<=450;x+=5) for(int z=-250;z<=300;z+=5){ double s=MountainHeight.slope(x,z); n++; sum+=s; if(s>1.7) steep++; if(s>4) vert++; }
 System.out.printf("mean slope %.2f, rock(>1.7) %.0f%%, sheer(>4) %.1f%%%n", sum/n, 100.0*steep/n, 100.0*vert/n);
}}
