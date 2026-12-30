package app.wavefold.player.data

import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path

fun main(args:Array<String>) {
    val dir=Path.of(args.single())
    fun codec(name:String)=FileChannel.open(dir.resolve(name)).use(LocalAacAlacMetadata::codec)
    check(codec("tone.aac")==LocalAacAlacMetadata.AAC)
    check(codec("tone.adts")==LocalAacAlacMetadata.AAC)
    check(codec("aac.m4a")==LocalAacAlacMetadata.AAC)
    check(codec("aac.mp4")==LocalAacAlacMetadata.AAC)
    check(codec("aac.alac")==LocalAacAlacMetadata.AAC)
    check(codec("alac.m4a")==LocalAacAlacMetadata.ALAC)
    check(codec("alac.mp4")==LocalAacAlacMetadata.ALAC)
    check(codec("tone.alac")==LocalAacAlacMetadata.ALAC)
    check(codec("fragmented-alac.m4a")==LocalAacAlacMetadata.ALAC)
    check(codec("mp3.mp4")==null) // not every MP4A sample description is AAC
    check(codec("fake.alac")==null)
    check(codec("truncated.aac")==null)
    check(codec("id3.aac")==LocalAacAlacMetadata.AAC)
    check(SmartMetadataFacts.quality(codec("aac.alac"),"alac",256,"LOSSLESS")=="HIGH")
    check(SmartMetadataFacts.quality(codec("tone.alac"),"alac",700)=="LOSSLESS")
    check(SmartMetadataFacts.quality(null,"alac",900,"LOSSLESS")==null)
    check(SmartMetadataFacts.quality(codec("tone.adts"),"adts",128)=="STANDARD")
    println("PASS: generated ADTS/AAC and M4A/MP4 ALAC, aliases, fragmented MP4, ID3-prefix ADTS, malformed/non-AAC MP4, actual codec vs misleading extension, lossless classification")
}
