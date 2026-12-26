package black.android.content.res;

import android.content.res.Configuration;
import android.util.DisplayMetrics;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Integer;
import java.lang.String;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.content.res.AssetManager")
public interface AssetManagerContext {
  @BMethodCheckNotProcess
  Method _check_addAssetPath(String String0);

  Integer addAssetPath(String String0);

  @BMethodCheckNotProcess
  Method _check_getConfiguration();

  Configuration getConfiguration();

  @BMethodCheckNotProcess
  Method _check_getDisplayMetrics();

  DisplayMetrics getDisplayMetrics();
}
