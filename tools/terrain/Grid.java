import com.daver.scp.world.MountainHeight;
public class Grid { public static void main(String[] a){ 
 for (int[] c : new int[][]{{93,-12},{96,18}}) { System.out.println("around "+c[0]+","+c[1]); for(int dz=-12;dz<=12;dz+=4){ StringBuilder sb=new StringBuilder(); for(int dx=-12;dx<=12;dx+=4) sb.append(String.format("%4d",(int)Math.round(MountainHeight.height(c[0]+dx,c[1]+dz)))); System.out.println(sb);} } } }
