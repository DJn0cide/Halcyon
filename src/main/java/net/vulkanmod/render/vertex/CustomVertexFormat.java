package net.vulkanmod.render.vertex;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

public class CustomVertexFormat {

    public static final VertexFormatElement ELEMENT_POSITION = new VertexFormatElement(0, 0,VertexFormatElement.Type.SHORT, VertexFormatElement.Usage.POSITION, 4);
    public static final VertexFormatElement ELEMENT_COLOR = new VertexFormatElement(1, 0, VertexFormatElement.Type.UINT, VertexFormatElement.Usage.COLOR, 1);
    public static final VertexFormatElement ELEMENT_UV0 = new VertexFormatElement(2, 0, VertexFormatElement.Type.USHORT, VertexFormatElement.Usage.UV, 2);

    /** Material word: table row (ushort) and 16 spare bits (ushort). docs/plans/M2/design.md. */
    public static final VertexFormatElement ELEMENT_MATERIAL = new VertexFormatElement(3, 0, VertexFormatElement.Type.USHORT, VertexFormatElement.Usage.GENERIC, 2);

    public static final VertexFormat COMPRESSED_TERRAIN =
            VertexFormat.builder()
                        .add("Position", ELEMENT_POSITION)
                        .add("UV0", ELEMENT_UV0)
                        .add("Color", ELEMENT_COLOR)
                        .add("Material", ELEMENT_MATERIAL)
                        .build();

    public static final VertexFormat NONE = VertexFormat.builder().build();
}
