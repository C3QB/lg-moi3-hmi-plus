package moi3.performance;

import de.vw.mib.graphics.mesh.VertexFormat;
import de.vw.mib.graphics.mesh.VertexFormat.VertexAttribute.DataType;
import de.vw.mib.graphics.mesh.VertexFormat.VertexAttribute.Semantic;

/** Two-dimensional positions with the H40 signature, which has no "normalized" argument. */
final class MeshFormat {
    private MeshFormat(){}
    static void position(VertexFormat format){format.addVertexAttribute(DataType.FLOAT,2,Semantic.POSITION);}
}
