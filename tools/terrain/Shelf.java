import com.daver.scp.world.MountainHeight;
public class Shelf { public static void main(String[] a){ int n=0,g=0,m=0,s=0; double mx=0,mn=1e9;
 for(int x=-20;x<=130;x+=3) for(int z=0;z<=70;z+=3){ double sl=MountainHeight.slope(x,z); n++; if(sl<0.4) g++; else if(sl<0.9) m++; else s++; double h=MountainHeight.height(x,z); mx=Math.max(mx,h); mn=Math.min(mn,h);} 
 System.out.printf("shelf: gentle %.0f%%, moderate %.0f%%, steep %.0f%%, height range %.0f..%.0f%n",100.0*g/n,100.0*m/n,100.0*s/n,mn,mx);}}
