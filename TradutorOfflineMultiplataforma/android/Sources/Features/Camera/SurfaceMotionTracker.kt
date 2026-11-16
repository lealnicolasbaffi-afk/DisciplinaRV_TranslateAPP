package br.edu.tradutoroffline.features.camera

import kotlin.math.*

/** Sparse patch registration between small grayscale previews. No OCR or translation. */
internal class SurfaceMotionTracker {
    data class Frame(val width: Int, val height: Int, val gray: IntArray)
    data class Motion(val a: Double, val b: Double, val c: Double,
                      val d: Double, val e: Double, val f: Double) {
        fun map(p: Vertex) = Vertex((a*p.x + b*p.y + c).toFloat(), (d*p.x + e*p.y + f).toFloat())
        fun map(q: TextQuad) = TextQuad(q.corners.map(::map))
    }
    private data class Match(val x: Double, val y: Double, val u: Double, val v: Double)
    private var previous: Frame? = null
    fun reset() { previous = null }

    fun update(frame: Frame): Motion? {
        val old = previous
        previous = frame
        if (old == null || old.width != frame.width || old.height != frame.height) return null
        val w = frame.width; val h = frame.height
        val features = mutableListOf<Pair<Int, Int>>()
        // Pick a corner in each cell: edges alone cannot constrain two-dimensional motion.
        for (cy in 16 until h-16 step 24) for (cx in 16 until w-16 step 24) {
            var best = 300.0; var point: Pair<Int, Int>? = null
            for (y in cy-6..cy+6 step 3) for (x in cx-6..cx+6 step 3) {
                var xx=0.0; var yy=0.0; var xy=0.0
                for (dy in -2..2) for (dx in -2..2) {
                    val i=(y+dy)*w+x+dx
                    val gx=old.gray[i+1]-old.gray[i-1]; val gy=old.gray[i+w]-old.gray[i-w]
                    xx+=gx*gx; yy+=gy*gy; xy+=gx*gy
                }
                val score=(xx*yy-xy*xy)/(xx+yy+1)
                if(score>best) { best=score; point=x to y }
            }
            point?.let { features+=it }
        }
        val matches=features.mapNotNull { (x,y) ->
            val forward=search(old,frame,x,y) ?: return@mapNotNull null
            val back=search(frame,old,forward.first,forward.second) ?: return@mapNotNull null
            if (hypot((back.first-x).toDouble(),(back.second-y).toDouble())>1.5) null
            else Match(x.toDouble(),y.toDouble(),forward.first.toDouble(),forward.second.toDouble())
        }
        if(matches.size<6) return null
        // Deterministic RANSAC rejects unrelated moving objects and ambiguous text patches.
        var inliers=emptyList<Match>()
        val random=java.util.Random(17)
        repeat(100) {
            val sample=List(3) { matches[random.nextInt(matches.size)] }
            val model=fit(sample) ?: return@repeat
            val accepted=matches.filter { m ->
                val p=model.map(Vertex(m.x.toFloat(),m.y.toFloat()))
                hypot(p.x-m.u,p.y-m.v)<2.2
            }
            if(accepted.size>inliers.size) inliers=accepted
        }
        if(inliers.size<6 || inliers.size< matches.size*0.45) return null
        val motion=fit(inliers) ?: return null
        val determinant=motion.a*motion.e-motion.b*motion.d
        if(determinant !in 0.65..1.5 || abs(motion.b)>0.35 || abs(motion.d)>0.35) return null
        return motion
    }

    private fun search(a: Frame,b: Frame,x: Int,y: Int): Pair<Int,Int>? {
        val w=a.width; val h=a.height
        var best=Double.MAX_VALUE; var result: Pair<Int,Int>?=null
        for(dy in -12..12) for(dx in -12..12) {
            val u=x+dx; val v=y+dy
            if(u<4 || v<4 || u>=w-4 || v>=h-4) continue
            var error=0.0
            for(py in -3..3) for(px in -3..3) {
                val diff=a.gray[(y+py)*w+x+px]-b.gray[(v+py)*w+u+px]
                error+=diff*diff
            }
            if(error<best) { best=error; result=u to v }
        }
        return if(best/49<900) result else null
    }

    private fun fit(matches: List<Match>): Motion? {
        val normal=Array(3) { DoubleArray(3) }; val u=DoubleArray(3); val v=DoubleArray(3)
        for(m in matches) {
            val row=doubleArrayOf(m.x,m.y,1.0)
            for(i in 0..2) {
                u[i]+=row[i]*m.u; v[i]+=row[i]*m.v
                for(j in 0..2) normal[i][j]+=row[i]*row[j]
            }
        }
        fun solve(rhs: DoubleArray): DoubleArray? {
            val matrix=Array(3) { i -> DoubleArray(4) { j -> if(j==3) rhs[i] else normal[i][j] } }
            for(i in 0..2) {
                val pivot=(i..2).maxBy { abs(matrix[it][i]) }
                if(abs(matrix[pivot][i])<1e-6) return null
                val temp=matrix[i]; matrix[i]=matrix[pivot]; matrix[pivot]=temp
                val div=matrix[i][i]; for(j in i..3) matrix[i][j]/=div
                for(k in 0..2) if(k!=i) {
                    val factor=matrix[k][i]; for(j in i..3) matrix[k][j]-=factor*matrix[i][j]
                }
            }
            return DoubleArray(3) { matrix[it][3] }
        }
        val x=solve(u) ?: return null; val y=solve(v) ?: return null
        return Motion(x[0],x[1],x[2],y[0],y[1],y[2])
    }
}
