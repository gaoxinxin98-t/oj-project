package com.bite.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "oj.ai")
public class AiProperties {

    private boolean enabled = true;

    private boolean userEnabled = true;

    private boolean adminEnabled = true;

    private boolean examEnabled = false;

    private String provider = "deepseek";

    private String model = "deepseek-chat";

    private int timeoutSeconds = 30;

    private int maxInputCodeLength = 12000;

    private Context context = new Context();

    private RateLimit rateLimit = new RateLimit();

    private Log log = new Log();

    private Rag rag = new Rag();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isUserEnabled() {
        return userEnabled;
    }

    public void setUserEnabled(boolean userEnabled) {
        this.userEnabled = userEnabled;
    }

    public boolean isAdminEnabled() {
        return adminEnabled;
    }

    public void setAdminEnabled(boolean adminEnabled) {
        this.adminEnabled = adminEnabled;
    }

    public boolean isExamEnabled() {
        return examEnabled;
    }

    public void setExamEnabled(boolean examEnabled) {
        this.examEnabled = examEnabled;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public int getMaxInputCodeLength() {
        return maxInputCodeLength;
    }

    public void setMaxInputCodeLength(int maxInputCodeLength) {
        this.maxInputCodeLength = maxInputCodeLength;
    }

    public Context getContext() {
        return context;
    }

    public void setContext(Context context) {
        this.context = context;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public void setRateLimit(RateLimit rateLimit) {
        this.rateLimit = rateLimit;
    }

    public Log getLog() {
        return log;
    }

    public void setLog(Log log) {
        this.log = log;
    }

    public Rag getRag() {
        return rag;
    }

    public void setRag(Rag rag) {
        this.rag = rag;
    }

    public static class Context {
        private String friendBaseUrl = "http://127.0.0.1:19090/friend";

        private String internalToken = "";

        public String getFriendBaseUrl() {
            return friendBaseUrl;
        }

        public void setFriendBaseUrl(String friendBaseUrl) {
            this.friendBaseUrl = friendBaseUrl;
        }

        public String getInternalToken() {
            return internalToken;
        }

        public void setInternalToken(String internalToken) {
            this.internalToken = internalToken;
        }
    }

    public static class RateLimit {
        private boolean enabled = true;

        private int userPerMinute = 5;

        private int ipPerMinute = 20;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getUserPerMinute() {
            return userPerMinute;
        }

        public void setUserPerMinute(int userPerMinute) {
            this.userPerMinute = userPerMinute;
        }

        public int getIpPerMinute() {
            return ipPerMinute;
        }

        public void setIpPerMinute(int ipPerMinute) {
            this.ipPerMinute = ipPerMinute;
        }
    }

    public static class Log {
        private Jdbc jdbc = new Jdbc();

        public Jdbc getJdbc() {
            return jdbc;
        }

        public void setJdbc(Jdbc jdbc) {
            this.jdbc = jdbc;
        }
    }

    public static class Jdbc {
        private boolean enabled = false;

        private String driverClassName = "com.mysql.cj.jdbc.Driver";

        private String url = "";

        private String username = "";

        private String password = "";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getDriverClassName() {
            return driverClassName;
        }

        public void setDriverClassName(String driverClassName) {
            this.driverClassName = driverClassName;
        }

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class Rag {
        private boolean enabled = false;

        private RedisStack redisStack = new RedisStack();

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public RedisStack getRedisStack() {
            return redisStack;
        }

        public void setRedisStack(RedisStack redisStack) {
            this.redisStack = redisStack;
        }
    }

    public static class RedisStack {
        private boolean enabled = false;

        private String indexName = "bitoj_ai_knowledge";

        private int topK = 3;

        private double similarityThreshold = 0.65;

        private int chunkSize = 1200;

        private int chunkOverlap = 120;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getIndexName() {
            return indexName;
        }

        public void setIndexName(String indexName) {
            this.indexName = indexName;
        }

        public int getTopK() {
            return topK;
        }

        public void setTopK(int topK) {
            this.topK = topK;
        }

        public double getSimilarityThreshold() {
            return similarityThreshold;
        }

        public void setSimilarityThreshold(double similarityThreshold) {
            this.similarityThreshold = similarityThreshold;
        }

        public int getChunkSize() {
            return chunkSize;
        }

        public void setChunkSize(int chunkSize) {
            this.chunkSize = chunkSize;
        }

        public int getChunkOverlap() {
            return chunkOverlap;
        }

        public void setChunkOverlap(int chunkOverlap) {
            this.chunkOverlap = chunkOverlap;
        }
    }
}
