import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;
import com.etheller.warsmash.viewer5.Bounds;
public final class BoundsAvailabilityTest {
 public static void main(String[]args){
  Bounds bounds=new Bounds();Ray ray=new Ray(new Vector3(0,0,10),new Vector3(0,0,-1));
  if(bounds.intersectRayFast(ray)||bounds.intersectRay(ray,new Vector3()))throw new AssertionError("Unloaded bounds must not hit");
  if(bounds.getBoundingBox()!=null||bounds.getEstimatedMaxZ()!=0)throw new AssertionError("Empty bounds state changed");
  bounds.z=7;bounds.r=3;if(bounds.getEstimatedMaxZ()!=10||bounds.getBoundingBox()!=null)throw new AssertionError("Sphere upper extent must not synthesize a box");
  bounds.fromExtents(new float[]{-1,-2,-3},new float[]{1,2,4},0);
  if(bounds.getEstimatedMaxZ()!=4||!bounds.intersectRayFast(ray))throw new AssertionError("Loaded bounds regression");
  System.out.println("PASS: unavailable bounds do not intersect; sphere extent is explicit; loaded box unchanged");
 }
}
