# Use the Maven environment for both building and running
FROM maven:3.9.6-eclipse-temurin-21
WORKDIR /app

# Copy your configuration and source code
COPY pom.xml .
COPY src ./src

# Expose the Grizzly Server port
EXPOSE 8080

# Compile and execute the application dynamically
# IMPORTANT: If your main file is named something else, change 'com.hft.Main' to match it!
CMD ["mvn", "clean", "compile", "exec:java", "-Dexec.mainClass=com.blackbird.hedgefund.bitcoin.App"]