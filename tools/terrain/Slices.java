import com.daver.scp.world.MountainHeight;
public class Slices { public static void main(String[] a){
 // north-south slices at several x, east-west slices at several z: print height every 20 blocks
 for (int x : new int[]{0, 60, 95, 150}) { StringBuilder sb=new StringBuilder("x="+x+" z-300..300: "); for(int z=-300;z<=300;z+=20) sb.append((int)MountainHeight.height(x,z)).append(' '); System.out.println(sb);}
 for (int z : new int[]{-15, 15, 60}) { StringBuilder sb=new StringBuilder("z="+z+" x-300..450: "); for(int x=-300;x<=450;x+=25) sb.append((int)MountainHeight.height(x,z)).append(' '); System.out.println(sb);}
 double max=0; String where="";
 for (double s=0;s<=1;s+=0.01){ } 
 // walkability along both paths: max slope within 2 blocks of the path line
 double[][][] P={MountainHeight.PATH_A_B, MountainHeight.PATH_B_HOLLOW}; double worst=0;
 for(double[][] p:P) for(int i=0;i+1<p.length;i++) for(double t=0;t<1;t+=0.02){ double x=p[i][0]+(p[i+1][0]-p[i][0])*t, z=p[i][1]+(p[i+1][1]-p[i][1])*t; double sl=MountainHeight.slope(x,z); if(sl>worst){worst=sl; where=(int)x+","+(int)z;} }
 System.out.println("worst slope on path "+worst+" at "+where);
 System.out.println("A y="+MountainHeight.height(0,0)+" B y="+MountainHeight.height(95,-15)+" hut y="+MountainHeight.height(96,16)+" hollow y="+MountainHeight.height(96,30));
}}
