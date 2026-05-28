package com.marvin.onboarding.util;

public class VectorUtility {

    // db to float array.
    public static float[] parseVector(String vectorStr) {
        //System.out.println("vector str before------: " + vectorStr);
        String cleaned = vectorStr.replaceAll("[\\[\\]]", "");
        //System.out.println("vector str after------: " + cleaned);

        String[] parts = cleaned.split(",");
        float[] vector = new float[parts.length];

        for (int i = 0; i < parts.length; i++) {
            vector[i] = Float.parseFloat(parts[i]);
        }
        return vector;
    }

    // float to pgvector
    public static String toPgVectorString(float[] embedding) {

        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < embedding.length; i++) {
            sb.append(String.format("%.8f", embedding[i]));
            if (i < embedding.length - 1) {
                sb.append(",");
            }
        }
        sb.append("]");
        return sb.toString();
    }

}
