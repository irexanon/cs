package black.android.os.storage;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.io.File;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.os.storage.StorageVolume")
public interface StorageVolumeContext {
  @BFieldSetNotProcess
  void _set_mInternalPath(final Object value);

  @BFieldCheckNotProcess
  Field _check_mInternalPath();

  @BFieldNotProcess
  File mInternalPath();

  @BFieldSetNotProcess
  void _set_mPath(final Object value);

  @BFieldCheckNotProcess
  Field _check_mPath();

  @BFieldNotProcess
  File mPath();
}
