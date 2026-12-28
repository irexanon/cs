package black.android.view;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.io.File;
import java.lang.Void;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.view.ThreadedRenderer")
public interface ThreadedRendererStatic {
  @BMethodCheckNotProcess
  Method _check_setupDiskCache(File File0);

  Void setupDiskCache(File File0);
}
