package za.co.tebza.toolbox;
import java.util.Arrays;
public class SmartSelectGeometryTest {
 static void at(int[] a,int[] b){if(!Arrays.equals(a,b))throw new AssertionError(Arrays.toString(a)+" != "+Arrays.toString(b));}
 public static void main(String[] args){
  at(SmartSelectGeometry.box(10,20,60,70,10,20,.5f,100,100),new int[]{0,0,100,100});
  at(SmartSelectGeometry.box(40,50,20,30,10,20,.5f,100,100),new int[]{20,20,40,40});
  at(SmartSelectGeometry.box(-50,-50,1000,1000,0,0,2f,50,50),new int[]{0,0,50,50});
  at(SmartSelectGeometry.box(100,100,100,100,0,0,1f,100,100),new int[]{99,99,1,1});
  System.out.println("Smart Select geometry: PASS");
 }
}
