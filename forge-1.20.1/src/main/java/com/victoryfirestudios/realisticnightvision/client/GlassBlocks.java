package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Glass (blocks, panes, stained, tinted, other mods') for thermal imagers: long wave infrared doesn't pass through
 * glass. {@link HeatSources} finds the blocks; here their shapes are drawn into a depth texture of their own, which the
 * thermal shaders compare the view's depth with. The game itself leaves the clear part of glass out of its depth.
 */
final class GlassBlocks {
   private static final Map<Block, Boolean> GLASS = new IdentityHashMap<>();
   private static final Long2ObjectOpenHashMap<Mesh> MESHES = new Long2ObjectOpenHashMap<>();
   private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
   private static int program;
   private static boolean failed;
   private static int uMatrix;
   private static int uOffset;
   private static int texture;
   private static int framebuffer;
   private static int width;
   private static int height;

   private static final class Mesh {
      private float[] data;
      private int vao;
      private int vbo;

      private void delete() {
         GL30.glDeleteVertexArrays(this.vao);
         GL15.glDeleteBuffers(this.vbo);
      }
   }

   private GlassBlocks() {
   }

   static boolean isGlass(BlockState state) {
      return GLASS.computeIfAbsent(state.getBlock(), block -> {
         String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
         return name.contains("glass") && !name.contains("glasswort") && !name.contains("hourglass") && !name.contains("glassless");
      }) && state.getLightEmission() == 0;
   }

   /** Adds a glass block's shape to its chunk's mesh data (x and z relative to the chunk). */
   static void add(FloatArrayList out, ClientLevel level, BlockState state, BlockPos pos, ChunkPos chunk) {
      float ox = pos.getX() - chunk.getMinBlockX();
      float oy = pos.getY();
      float oz = pos.getZ() - chunk.getMinBlockZ();
      for (AABB box : state.getShape(level, pos).toAabbs()) {
         for (Direction side : Direction.values()) {
            // No inner faces in a wall of glass.
            if (box.getSize() > 0.999) {
               BlockPos next = pos.relative(side);
               BlockState other = level.getBlockState(next);
               if (isGlass(other) && other.isCollisionShapeFullBlock(level, next)) {
                  continue;
               }
            }
            face(out, side, (float)box.minX + ox, (float)box.minY + oy, (float)box.minZ + oz,
               (float)box.maxX + ox, (float)box.maxY + oy, (float)box.maxZ + oz);
         }
      }
   }

   private static void face(FloatArrayList out, Direction side, float x0, float y0, float z0, float x1, float y1, float z1) {
      float[][] c;
      switch (side.getAxis()) {
         case X -> {
            float x = side == Direction.EAST ? x1 : x0;
            c = new float[][]{{x, y0, z0}, {x, y1, z0}, {x, y1, z1}, {x, y0, z1}};
         }
         case Y -> {
            float y = side == Direction.UP ? y1 : y0;
            c = new float[][]{{x0, y, z0}, {x1, y, z0}, {x1, y, z1}, {x0, y, z1}};
         }
         default -> {
            float z = side == Direction.SOUTH ? z1 : z0;
            c = new float[][]{{x0, y0, z}, {x1, y0, z}, {x1, y1, z}, {x0, y1, z}};
         }
      }
      for (int i : new int[]{0, 1, 2, 0, 2, 3}) {
         out.add(c[i][0]);
         out.add(c[i][1]);
         out.add(c[i][2]);
      }
   }

   static void put(long key, FloatArrayList list) {
      Mesh mesh = MESHES.get(key);
      if (list.isEmpty()) {
         remove(key);
         return;
      }
      float[] data = list.toFloatArray();
      if (mesh != null && Arrays.equals(mesh.data, data)) {
         return;
      }
      int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
      int prevBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
      if (mesh == null) {
         mesh = new Mesh();
         mesh.vao = GL30.glGenVertexArrays();
         mesh.vbo = GL15.glGenBuffers();
         MESHES.put(key, mesh);
      }
      mesh.data = data;
      GL30.glBindVertexArray(mesh.vao);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, mesh.vbo);
      GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
      GL20.glEnableVertexAttribArray(0);
      GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 0, 0L);
      GL30.glBindVertexArray(prevVao);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevBuffer);
   }

   static void remove(long key) {
      Mesh mesh = MESHES.remove(key);
      if (mesh != null) {
         mesh.delete();
      }
   }

   static void removeFar(ChunkPos centre, int radius) {
      for (Iterator<Map.Entry<Long, Mesh>> it = MESHES.entrySet().iterator(); it.hasNext();) {
         Map.Entry<Long, Mesh> entry = it.next();
         ChunkPos pos = new ChunkPos(entry.getKey());
         if (Math.max(Math.abs(pos.x - centre.x), Math.abs(pos.z - centre.z)) > radius) {
            entry.getValue().delete();
            it.remove();
         }
      }
   }

   static void clear() {
      MESHES.values().forEach(Mesh::delete);
      MESHES.clear();
   }

   /**
    * Draws the glass seen from {@code camera} into the depth texture (the caller restores framebuffer, viewport,
    * program, vertex array, depth test and depth mask). Returns the texture, or 0 if there is no glass around.
    */
   static int draw(Matrix4f viewProjection, Vec3 camera, int w, int h) {
      if (failed || MESHES.isEmpty()) {
         return 0;
      }
      if (program == 0) {
         program = ThermalScope.link("""
            #version 150
            in vec3 Position;
            uniform mat4 Matrix;
            uniform vec3 Offset;
            void main() {
                gl_Position = Matrix * vec4(Position + Offset, 1.0);
            }
            """, """
            #version 150
            out vec4 fragColor;
            void main() {
                fragColor = vec4(1.0);
            }
            """);
         if (program == 0) {
            failed = true;
            return 0;
         }
         uMatrix = GL20.glGetUniformLocation(program, "Matrix");
         uOffset = GL20.glGetUniformLocation(program, "Offset");
         // One attribute only: make sure it is the one the meshes use.
         GL20.glBindAttribLocation(program, 0, "Position");
         GL20.glLinkProgram(program);
         uMatrix = GL20.glGetUniformLocation(program, "Matrix");
         uOffset = GL20.glGetUniformLocation(program, "Offset");
         RealisticNightVision.LOGGER.info("[RNV] Thermal glass shader ready");
      }
      if (texture == 0 || width != w || height != h) {
         if (texture == 0) {
            texture = GL11.glGenTextures();
            framebuffer = GL30.glGenFramebuffers();
         }
         int prev = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
         GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT32F, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (java.nio.ByteBuffer)null);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, prev);
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
         GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, texture, 0);
         GL11.glDrawBuffer(GL11.GL_NONE);
         GL11.glReadBuffer(GL11.GL_NONE);
         if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            failed = true;
            RealisticNightVision.LOGGER.warn("[RNV] Thermal glass buffer not supported; thermals see through glass");
            return 0;
         }
         width = w;
         height = h;
      }
      int prevFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
      boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
      GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
      GL11.glViewport(0, 0, w, h);
      GL11.glDisable(GL11.GL_SCISSOR_TEST);
      GL11.glDisable(GL11.GL_STENCIL_TEST);
      GL11.glDisable(GL11.GL_CULL_FACE);
      GL11.glDepthMask(true);
      GL11.glClearDepth(1.0);
      GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
      GL11.glEnable(GL11.GL_DEPTH_TEST);
      GL11.glDepthFunc(GL11.GL_LEQUAL);
      GL20.glUseProgram(program);
      MATRIX.clear();
      viewProjection.get(MATRIX);
      GL20.glUniformMatrix4fv(uMatrix, false, MATRIX);
      for (Map.Entry<Long, Mesh> entry : MESHES.entrySet()) {
         ChunkPos pos = new ChunkPos(entry.getKey());
         GL20.glUniform3f(uOffset, (float)(pos.getMinBlockX() - camera.x), (float)-camera.y, (float)(pos.getMinBlockZ() - camera.z));
         Mesh mesh = entry.getValue();
         GL30.glBindVertexArray(mesh.vao);
         GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, mesh.data.length / 3);
      }
      GL11.glDepthFunc(prevFunc);
      GL11.glDisable(GL11.GL_DEPTH_TEST);
      GL11.glDepthMask(false);
      if (cull) {
         GL11.glEnable(GL11.GL_CULL_FACE);
      }
      return texture;
   }
}
