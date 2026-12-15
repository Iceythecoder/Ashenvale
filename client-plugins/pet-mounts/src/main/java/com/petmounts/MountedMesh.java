package com.petmounts;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import net.runelite.api.Model;

/** Bridges the native model-combining constructor on the revision 228 client. */
final class MountedMesh
{
	private final Class<?> modelType;
	private final Constructor<?> constructor;

	static MountedMesh find(Model sample)
	{
		try
		{
			return new MountedMesh(sample.getClass());
		}
		catch (NoSuchMethodException e)
		{
			return null;
		}
	}

	private MountedMesh(Class<?> modelType) throws NoSuchMethodException
	{
		this.modelType = modelType;
		constructor = modelType.getConstructor(Array.newInstance(modelType, 0).getClass(), int.class);
	}

	Model merge(Model... pieces) throws ReflectiveOperationException
	{
		Object array = Array.newInstance(modelType, pieces.length);
		int count = 0;
		for (Model piece : pieces)
		{
			if (piece != null) Array.set(array, count++, piece);
		}
		return (Model) constructor.newInstance(array, count);
	}

	static void translate(Model target, int start, int count, float x, float y, float z)
	{
		float[] xs = target.getVerticesX();
		float[] ys = target.getVerticesY();
		float[] zs = target.getVerticesZ();
		for (int i = start; i < start + count; i++)
		{
			xs[i] += x;
			ys[i] += y;
			zs[i] += z;
		}
	}
}
