# Regras da versão final (R8 encolhe e renomeia o código).

# IMPORTANTE: os nomes das enums são gravados no banco (Room), nos backups, nas preferências
# e no envio de suporte (ex.: "TOLL", "RECEIVED", "PROBLEM"). Se o R8 renomeasse as constantes,
# dados antigos não seriam lidos e backups não restaurariam. Por isso as enums do app ficam intactas.
-keep enum br.com.rotadagestao.** { *; }

# Entidades e DAOs do Room, tarefas do WorkManager e o atualizador.
-keep class br.com.rotadagestao.data.** { *; }
-keep class br.com.rotadagestao.work.** { *; }
-keep class br.com.rotadagestao.update.** { *; }

# Mantém nomes de arquivo e linha nos relatórios de erro (com o mapping.txt enviado à Play).
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*
-renamesourcefileattribute SourceFile
