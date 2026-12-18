package com.victoryfirestudios.realisticnightvision.client;

import com.seibel.distanthorizons.api.methods.events.DhApiEventRegister;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import org.joml.Matrix4f;

/** The camera Distant Horizons draws its far terrain with. Only loaded when Distant Horizons is installed. */
final class DistantHorizonsCamera extends DhApiBeforeRenderEvent {
   /** From its clip space to the world around the camera. */
   static final Matrix4f INVERSE = new Matrix4f();
   static boolean known;

   static void register() {
      DhApiEventRegister.on(DhApiBeforeRenderEvent.class, new DistantHorizonsCamera());
   }

   @Override
   public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
      DhApiRenderParam param = event.value;
      if (param != null && param.dhProjectionMatrix != null && param.dhModelViewMatrix != null) {
         matrix(param.dhProjectionMatrix).mul(matrix(param.dhModelViewMatrix), INVERSE).invert();
         known = INVERSE.isFinite();
      }
   }

   /** Distant Horizons numbers its values row first, JOML column first. */
   private static Matrix4f matrix(DhApiMat4f m) {
      return new Matrix4f(m.m00, m.m10, m.m20, m.m30, m.m01, m.m11, m.m21, m.m31, m.m02, m.m12, m.m22, m.m32, m.m03, m.m13, m.m23, m.m33);
   }
}
