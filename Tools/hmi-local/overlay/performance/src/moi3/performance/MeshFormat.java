package moi3.performance;

import de.vw.mib.graphics.mesh.VertexFormat;
import de.vw.mib.graphics.mesh.VertexFormat.VertexAttribute.DataType;
import de.vw.mib.graphics.mesh.VertexFormat.VertexAttribute.Semantic;

/** Two-dimensional positions. H40 has another signature, see Tools/hmi-h40. */
final class MeshFormat {
    private MeshFormat(){}
    static void position(VertexFormat format){format.addVertexAttribute(DataType.FLOAT,2,false,Semantic.POSITION);}
}
