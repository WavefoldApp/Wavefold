package app.wavefold.player.data
import java.io.File
fun main(args:Array<String>){
    require(args.size==2)
    val src=File(args[0]);val original=src.readBytes()
    val doc=checkNotNull(LocalMetadataEdit.open(original.size.toLong()){at,n->
        if(at>=0&&at+n<=original.size)original.copyOfRange(at.toInt(),at.toInt()+n)else null
    })
    val edited=checkNotNull(doc.plan(mapOf(LocalMetadataEdit.Field.TITLE to "Teste de metadados",
        LocalMetadataEdit.Field.ARTIST to "Artista de teste",LocalMetadataEdit.Field.ALBUM to "Álbum de teste",
        LocalMetadataEdit.Field.GENRE to "Teste", LocalMetadataEdit.Field.TRACK to "2/9")))
    val result=original.copyOfRange(0,edited.offset.toInt())+edited.after+
        original.copyOfRange(edited.offset.toInt()+edited.before.size,original.size)
    File(args[1]).writeBytes(result)
    println("${src.extension}: ${doc.snapshot.format}, inPlace=${edited.inPlace}, verified output ${result.size}")
}
