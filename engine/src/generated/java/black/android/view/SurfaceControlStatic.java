package black.android.view;

import android.graphics.Bitmap;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.view.SurfaceControl")
public interface SurfaceControlStatic {
  @BMethodCheckNotProcess
  Method _check_screnshot(int int0, int int1);

  Bitmap screnshot(int int0, int int1);
}
