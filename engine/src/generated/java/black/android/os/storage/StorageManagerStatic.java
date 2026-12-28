package black.android.os.storage;

import android.os.storage.StorageVolume;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.os.storage.StorageManager")
public interface StorageManagerStatic {
  @BMethodCheckNotProcess
  Method _check_getVolumeList(int int0, int int1);

  StorageVolume[] getVolumeList(int int0, int int1);
}
