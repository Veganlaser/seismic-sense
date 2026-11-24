package com.seismicsense.client;

import java.util.Optional;
import java.util.OptionalDouble;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;


/**
 * Draws the seismic-sense view (Minecraft 26.2 rendering).
 *
 * <p>This is the version-specific part of the mod, and works on every loader:
 * it is driven only by our own mixins on Minecraft's LevelRenderer.
 * <ol>
 * <li>Start of the world render: snapshot what to show, build and upload vertices.</li>
 * <li>{@link com.seismicsense.client.mixin.TranslucentFeaturesMixin}: right after
 *     translucent terrain, open our own render pass on the main target and draw,
 *     so the darkness covers the world and entities but not the HUD or your hand.</li>
 * </ol>
 *
 * Two draws are made: a nearly-opaque black box around the camera (the
 * darkness, ignores depth) and the glowing outlines of revealed block faces
 * (depth-tested so you only see surfaces that face you).
 */
public final class SeismicRenderer {
	/** Darkness: filled quads, no depth test, so it covers everything already drawn. */
	// Not passed to RenderPipelines.register(): that's private in vanilla (only
	// Fabric opens it up). Minecraft compiles and caches any pipeline the first
	// time it's used, so building it is enough, and works on every loader.
	private static final RenderPipeline DARKNESS = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withLocation(SeismicCommon.id("pipeline/darkness"))
			.withDepthStencilState(Optional.empty())
			.build();

	/** Revealed faces: filled quads with the normal depth test, drawn on top of the darkness. */
	private static final RenderPipeline REVEAL = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withLocation(SeismicCommon.id("pipeline/reveal"))
			.build();

	/** Each face is fill + 4 edges + pixel-ripple runs; each quad is 4 vertices of 16 bytes. */
	private static final int MAX_FACES_DRAWN = 8000;
	private static final int BUFFER_BYTES = 16 * 1024 * 1024;

	private static final StagedVertexBuffer STAGED_BUFFER =
			new StagedVertexBuffer(() -> "Seismic Sense Buffer", BUFFER_BYTES);

	private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
	private static final Vector3f MODEL_OFFSET = new Vector3f();
	private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

	/** Push revealed faces this far off the block so they don't z-fight with it. */
	private static final float FACE_INFLATE = 0.004f;

	// Face geometry, same order as PulseTracker.FACE_OFFSETS (down, up, north, south, west, east).
	// For each face: origin corner, then the "u" and "v" directions. Corners go
	// origin -> +u -> +u+v -> +v, which is counter-clockwise seen from outside.
	private static final float[][] FACE_ORIGIN = {
			{0, 0, 0}, {0, 1, 1}, {1, 0, 0}, {0, 0, 1}, {0, 0, 0}, {1, 0, 1}
	};
	private static final float[][] FACE_U = {
			{1, 0, 0}, {1, 0, 0}, {-1, 0, 0}, {1, 0, 0}, {0, 0, 1}, {0, 0, -1}
	};
	private static final float[][] FACE_V = {
			{0, 0, 1}, {0, 0, -1}, {0, 1, 0}, {0, 1, 0}, {0, 1, 0}, {0, 1, 0}
	};

	private static volatile Snapshot snapshot;
	private static StagedVertexBuffer.Draw darknessDraw;
	private static StagedVertexBuffer.Draw revealDraw;
	private static StagedVertexBuffer.Draw entityDraw;
	private static boolean drawnThisFrame = true;

	private SeismicRenderer() {
	}

	/** True between one frame's {@link #beginFrame} and the next. */
	private static boolean frameOpen = false;

	/**
	 * Called at the very start of each world render (see LevelRendererMixin),
	 * with the camera position for this frame. Finishes the previous frame's
	 * buffer, takes a fresh snapshot of what to show, and builds + uploads this
	 * frame's vertices. The draw itself happens later, in {@link #draw}.
	 */
	public static void beginFrame(Vec3 camera) {
		if (frameOpen) STAGED_BUFFER.endFrame();
		frameOpen = true;

		darknessDraw = null;
		revealDraw = null;
		entityDraw = null;
		drawnThisFrame = false;

		snapshot = SeismicState.shouldRender()
				? new Snapshot(SeismicState.darkness(), PulseTracker.snapshotBoxes(), CreatureSense.snapshotEntities())
				: null;
		prepare(camera);
	}

	// ------------------------------------------------------------------------
	// Build + upload
	// ------------------------------------------------------------------------

	private static void prepare(Vec3 camera) {
		Snapshot s = snapshot;
		if (s == null) return;

		float darknessAlpha = SeismicConfig.DARKNESS_ALPHA * s.darkness();
		boolean any = false;

		if (darknessAlpha > 0.001f) {
			darknessDraw = appendDraw(DARKNESS);
			VertexConsumer builder = STAGED_BUFFER.getVertexBuilder(darknessDraw);
			emitDarknessBox(builder, new Matrix4f(), darknessAlpha);
			any = true;
		}

		Matrix4f matrix = new Matrix4f().translate((float) -camera.x, (float) -camera.y, (float) -camera.z);

		if (s.faces().length > 0 && s.darkness() > 0.001f) {
			revealDraw = appendDraw(REVEAL);
			VertexConsumer builder = STAGED_BUFFER.getVertexBuilder(revealDraw);
			emitBoxes(builder, matrix, s.faces(), s.darkness());
			any = true;
		}

		if (s.entities().length > 0 && s.darkness() > 0.001f) {
			// Same no-depth pipeline as the darkness, so creatures show through walls.
			entityDraw = appendDraw(DARKNESS);
			VertexConsumer builder = STAGED_BUFFER.getVertexBuilder(entityDraw);
			emitEntities(builder, matrix, s.entities(), s.darkness());
			any = true;
		}

		if (any) STAGED_BUFFER.upload();
	}

	private static StagedVertexBuffer.Draw appendDraw(RenderPipeline pipeline) {
		VertexFormat format = pipeline.getVertexFormatBinding(0);
		PrimitiveTopology primitive = pipeline.getPrimitiveTopology();
		return STAGED_BUFFER.appendDraw(format, primitive,
				primitive == PrimitiveTopology.QUADS ? RenderSystem.getProjectionType().vertexSorting() : null);
	}

	private static void emitDarknessBox(VertexConsumer b, Matrix4fc m, float alpha) {
		// A 1-block cube centred on the camera. Both windings are emitted so it
		// shows from the inside no matter what culling the pipeline uses.
		for (int f = 0; f < 6; f++) {
			float[] o = FACE_ORIGIN[f], u = FACE_U[f], v = FACE_V[f];
			float x = o[0] - 0.5f, y = o[1] - 0.5f, z = o[2] - 0.5f;
			float[][] c = {
					{x, y, z},
					{x + u[0], y + u[1], z + u[2]},
					{x + u[0] + v[0], y + u[1] + v[1], z + u[2] + v[2]},
					{x + v[0], y + v[1], z + v[2]}
			};
			for (int i = 0; i < 4; i++) vertex(b, m, c[i], 0f, 0f, 0f, alpha);
			for (int i = 3; i >= 0; i--) vertex(b, m, c[i], 0f, 0f, 0f, alpha);
		}
	}

	/** One texture pixel: Minecraft textures are 16x16 per block. */
	private static final float PX = 1f / 16f;
	/** Largest face we trace pixel-by-pixel (in pixels per side); bigger faces just get edges + fill. */
	private static final int MAX_FACE_PIXELS = 32;

	/**
	 * Draws every revealed box (see {@link PulseTracker#snapshotBoxes()}) in a
	 * Minecraft pixel style:
	 * <ul>
	 * <li>a very dark fill so objects read as solid shapes;</li>
	 * <li>crisp edges exactly one texture-pixel wide, like the block selection outline;</li>
	 * <li>ripples traced on the 16x16 texture grid, so rings come out as blocky
	 *     pixel staircases, like a circle in pixel art;</li>
	 * <li>sculk colours, stepping down through a few fixed brightness levels as
	 *     things fade, instead of a smooth fade.</li>
	 * </ul>
	 * The ripples are still generated from the terrain: each pixel's distance to
	 * where its vibration started decides whether it lies on a ring.
	 */
	private static void emitBoxes(VertexConsumer b, Matrix4fc m, float[] boxes, float fade) {
		final int stride = PulseTracker.SNAPSHOT_STRIDE;
		final float spacing = SeismicConfig.RIPPLE_SPACING;
		final int[] palette = SeismicConfig.palette();
		final int steps = palette.length;
		int facesDrawn = 0;

		float[] u = new float[3], v = new float[3];
		boolean[] lit = new boolean[MAX_FACE_PIXELS * MAX_FACE_PIXELS];

		for (int k = 0; k + stride <= boxes.length && facesDrawn < MAX_FACES_DRAWN; k += stride) {
			float x0 = boxes[k], y0 = boxes[k + 1], z0 = boxes[k + 2];
			float sx = boxes[k + 3] - x0, sy = boxes[k + 4] - y0, sz = boxes[k + 5] - z0;
			int mask = (int) boxes[k + 6];
			float strength = Math.min(boxes[k + 7], 1f);
			int kind = (int) boxes[k + 8];
			float ox = boxes[k + 9], oy = boxes[k + 10], oz = boxes[k + 11];
			float phase = boxes[k + 12];
			if (strength <= 0.004f) continue;

			// Stepped fade: snap strength to one of the palette's brightness levels.
			int level = Mth.clamp(Mth.ceil(strength * steps), 1, steps);
			float stepAlpha = level / (float) steps;
			int lineColor = palette[level - 1];
			int edgeColor = palette[Math.max(0, level - 1 - SeismicConfig.EDGE_STEPS_DIMMER)];
			float lineAlpha = (0.45f + 0.55f * stepAlpha) * fade;
			float edgeAlpha = lineAlpha * SeismicConfig.EDGE_ALPHA;
			float fillAlpha = SeismicConfig.FILL_ALPHA * stepAlpha * fade;
			boolean drawEdges = SeismicConfig.PIXEL_EDGES;

			if (kind == PulseTracker.KIND_PASSABLE) {
				// Grass, flowers...: faint ripples only, never edges or fill, so they never look solid.
				lineAlpha *= SeismicConfig.PASSABLE_ALPHA_FACTOR;
				drawEdges = false;
				fillAlpha = 0f;
			} else if (kind == PulseTracker.KIND_FLUID) {
				lineColor = shade(SeismicConfig.FLUID_COLOR, 0.5f + 0.5f * stepAlpha);
				edgeColor = shade(SeismicConfig.FLUID_COLOR, 0.35f);
				drawEdges = false;
			}

			float lr = r(lineColor), lg = g(lineColor), lb = bl(lineColor);
			float er = r(edgeColor), eg = g(edgeColor), eb = bl(edgeColor);
			int fc = SeismicConfig.fillColor();
			float fr = r(fc), fg = g(fc), fb = bl(fc);

			for (int f = 0; f < 6; f++) {
				if ((mask & (1 << f)) == 0) continue;

				int[] n = PulseTracker.FACE_OFFSETS[f];
				float[] o = FACE_ORIGIN[f], fu = FACE_U[f], fv = FACE_V[f];
				u[0] = fu[0] * sx; u[1] = fu[1] * sy; u[2] = fu[2] * sz;
				v[0] = fv[0] * sx; v[1] = fv[1] * sy; v[2] = fv[2] * sz;
				float lenU = Math.abs(u[0] + u[1] + u[2]);
				float lenV = Math.abs(v[0] + v[1] + v[2]);
				if (lenU < 1e-4f || lenV < 1e-4f) continue;

				float fx = x0 + o[0] * sx + n[0] * FACE_INFLATE;
				float fy = y0 + o[1] * sy + n[1] * FACE_INFLATE;
				float fz = z0 + o[2] * sz + n[2] * FACE_INFLATE;

				if (fillAlpha > 0.001f) {
					subQuad(b, m, fx, fy, fz, u, v, 0f, 1f, 0f, 1f, fr, fg, fb, fillAlpha);
				}

				// One-pixel edges, like the block selection outline.
				if (drawEdges && edgeAlpha > 0.001f) {
					float wu = Math.min(PX / lenU, 0.5f);
					float wv = Math.min(PX / lenV, 0.5f);
					subQuad(b, m, fx, fy, fz, u, v, 0f, 1f, 0f, wv, er, eg, eb, edgeAlpha);
					subQuad(b, m, fx, fy, fz, u, v, 0f, 1f, 1f - wv, 1f, er, eg, eb, edgeAlpha);
					subQuad(b, m, fx, fy, fz, u, v, 0f, wu, wv, 1f - wv, er, eg, eb, edgeAlpha);
					subQuad(b, m, fx, fy, fz, u, v, 1f - wu, 1f, wv, 1f - wv, er, eg, eb, edgeAlpha);
				}

				// Pixel ripples.
				int nU = Math.max(1, Math.round(lenU / PX));
				int nV = Math.max(1, Math.round(lenV / PX));
				if (nU <= MAX_FACE_PIXELS && nV <= MAX_FACE_PIXELS && lineAlpha > 0.001f) {
					java.util.Arrays.fill(lit, 0, nU * nV, false);
					boolean any = false;

					// Trace each pixel row, then each pixel column, so steep and shallow
					// rings both come out as connected staircases.
					for (int j = 0; j < nV; j++) {
						float bc = (j + 0.5f) / nV;
						float d0 = dist(fx, fy, fz, u, v, 0f, bc, ox, oy, oz) - phase;
						float d1 = dist(fx, fy, fz, u, v, 1f, bc, ox, oy, oz) - phase;
						any |= markLine(lit, j * nU, 1, nU, d0, d1, spacing);
					}
					for (int i = 0; i < nU; i++) {
						float ac = (i + 0.5f) / nU;
						float d0 = dist(fx, fy, fz, u, v, ac, 0f, ox, oy, oz) - phase;
						float d1 = dist(fx, fy, fz, u, v, ac, 1f, ox, oy, oz) - phase;
						any |= markLine(lit, i, nU, nV, d0, d1, spacing);
					}

					// Emit lit pixels, merging runs along each row into one quad.
					if (any) {
						for (int j = 0; j < nV; j++) {
							int row = j * nU;
							int i = 0;
							while (i < nU) {
								if (!lit[row + i]) { i++; continue; }
								int start = i;
								while (i < nU && lit[row + i]) i++;
								subQuad(b, m, fx, fy, fz, u, v,
										start / (float) nU, i / (float) nU,
										j / (float) nV, (j + 1) / (float) nV,
										lr, lg, lb, lineAlpha);
							}
						}
					}
				}
				facesDrawn++;
			}
		}
	}

	/**
	 * Marks the pixels along one row or column that a ring passes through.
	 * Distance is treated as linear along the line, between d0 (start) and d1 (end).
	 */
	private static boolean markLine(boolean[] lit, int first, int step, int count, float d0, float d1, float spacing) {
		boolean any = false;
		float lo = Math.min(d0, d1), hi = Math.max(d0, d1);
		float span = d1 - d0;

		if (Math.abs(span) < 1e-5f) {
			// The whole line is (almost) the same distance: lit only if it sits on a ring.
			float nearest = Math.round(d0 / spacing) * spacing;
			if (Math.abs(d0 - nearest) < PX * 0.5f) {
				for (int c = 0; c < count; c++) lit[first + c * step] = true;
				return true;
			}
			return false;
		}

		int kStart = Mth.ceil(lo / spacing);
		int kEnd = Mth.floor(hi / spacing);
		for (int ring = kStart; ring <= kEnd; ring++) {
			float t = (ring * spacing - d0) / span;
			if (t < 0f || t > 1f) continue;
			int idx = Math.min(count - 1, (int) (t * count));
			lit[first + idx * step] = true;
			any = true;
		}
		return any;
	}

	/** Distance from the vibration origin to a point on a face (face coords a, b in 0..1). */
	private static float dist(float fx, float fy, float fz, float[] u, float[] v, float a, float b,
			float ox, float oy, float oz) {
		float dx = fx + u[0] * a + v[0] * b - ox;
		float dy = fy + u[1] * a + v[1] * b - oy;
		float dz = fz + u[2] * a + v[2] * b - oz;
		return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static float r(int rgb) { return ((rgb >> 16) & 0xFF) / 255f; }
	private static float g(int rgb) { return ((rgb >> 8) & 0xFF) / 255f; }
	private static float bl(int rgb) { return (rgb & 0xFF) / 255f; }

	private static int shade(int rgb, float k) {
		int rr = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k));
		int gg = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k));
		int bb = Math.min(255, Math.round((rgb & 0xFF) * k));
		return (rr << 16) | (gg << 8) | bb;
	}

	/**
	 * Draws sensed creatures as stacked horizontal rings (a "sliced" silhouette),
	 * visible through walls. Each creature carries its own colour: players use
	 * their Locator Bar colour, mobs the normal sense colour.
	 * Input: {@link CreatureSense#STRIDE} floats per creature.
	 */
	private static void emitEntities(VertexConsumer b, Matrix4fc m, float[] ents, float fade) {
		final int stride = CreatureSense.STRIDE;
		final float spacing = SeismicConfig.ENTITY_RING_SPACING;
		final int segments = SeismicConfig.ENTITY_RING_SEGMENTS;
		final float half = 0.5f * SeismicConfig.RIPPLE_THICKNESS * 1.2f;

		for (int k = 0; k + stride <= ents.length; k += stride) {
			float minX = ents[k], minY = ents[k + 1], minZ = ents[k + 2];
			float maxX = ents[k + 3], maxY = ents[k + 4], maxZ = ents[k + 5];
			float alpha = ents[k + 6] * fade;
			float r = ents[k + 7], g = ents[k + 8], bl = ents[k + 9];
			float height = maxY - minY;
			if (height < 0.05f) continue;

			float cx = (minX + maxX) * 0.5f, cz = (minZ + maxZ) * 0.5f;
			float hx = (maxX - minX) * 0.5f, hz = (maxZ - minZ) * 0.5f;

			int kStart = Mth.ceil(minY / spacing);
			int kEnd = Mth.floor(maxY / spacing);
			for (int line = kStart; line <= kEnd; line++) {
				float y = line * spacing;
				float t = (y - minY) / height;
				float profile = bodyProfile(t);
				if (profile <= 0.02f) continue;
				float rx = hx * profile, rz = hz * profile;

				for (int i = 0; i < segments; i++) {
					double a0 = Math.PI * 2 * i / segments;
					double a1 = Math.PI * 2 * (i + 1) / segments;
					float x0 = cx + (float) Math.cos(a0) * rx, z0 = cz + (float) Math.sin(a0) * rz;
					float x1 = cx + (float) Math.cos(a1) * rx, z1 = cz + (float) Math.sin(a1) * rz;
					// Outward-facing ribbon segment.
					b.addVertex(m, x1, y - half, z1).setColor(r, g, bl, alpha);
					b.addVertex(m, x0, y - half, z0).setColor(r, g, bl, alpha);
					b.addVertex(m, x0, y + half, z0).setColor(r, g, bl, alpha);
					b.addVertex(m, x1, y + half, z1).setColor(r, g, bl, alpha);
				}
			}
		}
	}

	/** Rounded body outline from feet (t=0) to top (t=1), so creatures look like capsules, not boxes. */
	private static float bodyProfile(float t) {
		float e = Math.abs(2f * t - 1f);
		return (float) Math.sqrt(Math.max(0.0, 1.0 - Math.pow(e, 6)));
	}

	/** A rectangle on a face, spanning [a0,a1] along u and [b0,b1] along v. */
	private static void subQuad(VertexConsumer buf, Matrix4fc m, float ox, float oy, float oz,
			float[] u, float[] v, float a0, float a1, float b0, float b1,
			float r, float g, float b, float alpha) {
		buf.addVertex(m, ox + u[0] * a0 + v[0] * b0, oy + u[1] * a0 + v[1] * b0, oz + u[2] * a0 + v[2] * b0).setColor(r, g, b, alpha);
		buf.addVertex(m, ox + u[0] * a1 + v[0] * b0, oy + u[1] * a1 + v[1] * b0, oz + u[2] * a1 + v[2] * b0).setColor(r, g, b, alpha);
		buf.addVertex(m, ox + u[0] * a1 + v[0] * b1, oy + u[1] * a1 + v[1] * b1, oz + u[2] * a1 + v[2] * b1).setColor(r, g, b, alpha);
		buf.addVertex(m, ox + u[0] * a0 + v[0] * b1, oy + u[1] * a0 + v[1] * b1, oz + u[2] * a0 + v[2] * b1).setColor(r, g, b, alpha);
	}

	private static void vertex(VertexConsumer b, Matrix4fc m, float[] p, float r, float g, float bl, float a) {
		b.addVertex(m, p[0], p[1], p[2]).setColor(r, g, bl, a);
	}

	// ------------------------------------------------------------------------
	// Draw (called from TranslucentFeaturesMixin, after translucent terrain + features)
	// ------------------------------------------------------------------------

	/** Opens a render pass on the main framebuffer (keeping its colour and depth) and draws into it. */
	public static void drawAfterTranslucent() {
		if (drawnThisFrame) return;
		if (darknessDraw == null && revealDraw == null && entityDraw == null) {
			drawnThisFrame = true;
			return;
		}
		RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
				() -> "Seismic Sense", target.getColorTextureView(), Optional.empty(),
				target.getDepthTextureView(), OptionalDouble.empty())) {
			draw(renderPass);
		}
	}

	public static void draw(RenderPass renderPass) {
		if (drawnThisFrame) return; // the hooked method can run more than once per frame
		drawnThisFrame = true;
		if (darknessDraw == null && revealDraw == null && entityDraw == null) return;

		GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
				.writeTransform(RenderSystem.getModelViewMatrixCopy(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

		renderPass.pushDebugGroup(() -> "Seismic Sense");
		drawOne(renderPass, darknessDraw, DARKNESS, dynamicTransforms);
		drawOne(renderPass, revealDraw, REVEAL, dynamicTransforms);
		drawOne(renderPass, entityDraw, DARKNESS, dynamicTransforms);
		renderPass.popDebugGroup();
	}

	private static void drawOne(RenderPass renderPass, StagedVertexBuffer.Draw draw, RenderPipeline pipeline, GpuBufferSlice transforms) {
		if (draw == null) return;
		StagedVertexBuffer.ExecuteInfo info = STAGED_BUFFER.getExecuteInfo(draw);
		if (info == null) return;

		renderPass.setPipeline(pipeline);
		RenderSystem.bindDefaultUniforms(renderPass);
		renderPass.setUniform("DynamicTransforms", transforms);
		renderPass.setVertexBuffer(0, info.vertexBuffer().slice());
		renderPass.setIndexBuffer(info.indexBuffer(), info.indexType());
		renderPass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
	}

	public static void close() {
		STAGED_BUFFER.close();
	}

	/** Immutable copy of everything the renderer needs for one frame. */
	private record Snapshot(float darkness, float[] faces, float[] entities) {
	}
}
