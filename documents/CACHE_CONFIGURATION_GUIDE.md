# Cache Configuration Examples

## application.properties - Cache Settings

```properties
# ==================== RESPONSE CACHE CONFIGURATION ====================

# Cache Time-To-Live (in milliseconds)
# Default: 86400000 (24 hours)
# Examples:
#   12 hours  = 43200000
#   24 hours  = 86400000
#   7 days    = 604800000
cache.ttl.milliseconds=86400000

# Maximum cache size (number of responses)
# Default: 1000
# When full, least recently used entries are evicted
cache.max.size=1000

# Similarity threshold (0.0 to 1.0)
# Default: 0.75 (75%)
# Higher = stricter matching, Lower = more lenient
# Examples:
#   0.70 = More lenient, catches variations
#   0.75 = Balanced (recommended)
#   0.85 = Very strict, only exact-like matches
cache.similarity.threshold=0.75

# Enable/disable caching
cache.enabled=true

# Enable cache statistics logging
cache.stats.logging.enabled=true

# Log cache stats every N seconds (0 = disabled)
cache.stats.log.interval.seconds=300

# ==================== QUERY BATCHING CONFIGURATION ====================

# Batch window (in milliseconds)
# Time to wait before processing a batch
# Default: 2000 (2 seconds)
batch.window.milliseconds=2000

# Minimum batch size
# Minimum queries needed to trigger batch processing
# Default: 3
batch.min.size=3

# Batch similarity threshold
# Default: 0.70 (70%)
batch.similarity.threshold=0.70

# Enable/disable query batching
batch.enabled=true

# ==================== MONITORING ====================

# Performance monitoring
monitoring.enabled=true
monitoring.log.cache.operations=true
monitoring.log.api.calls=true

# Alert if cache hit rate drops below threshold
monitoring.cache.hit.rate.alert.threshold=0.6

```

## Environment-Specific Configurations

### Production Configuration

```properties
# Production: Larger cache, longer TTL, stricter matching
cache.ttl.milliseconds=604800000
cache.max.size=5000
cache.similarity.threshold=0.80
cache.stats.log.interval.seconds=600
batch.window.milliseconds=3000
batch.min.size=5
monitoring.cache.hit.rate.alert.threshold=0.70
```

### Development Configuration

```properties
# Development: Smaller cache, shorter TTL, lenient matching
cache.ttl.milliseconds=3600000
cache.max.size=100
cache.similarity.threshold=0.60
cache.stats.log.interval.seconds=60
batch.window.milliseconds=1000
batch.min.size=2
monitoring.cache.hit.rate.alert.threshold=0.30
```

### Load Testing Configuration

```properties
# Load Test: Maximum cache for testing capacity
cache.ttl.milliseconds=86400000
cache.max.size=10000
cache.similarity.threshold=0.75
cache.stats.log.interval.seconds=30
batch.window.milliseconds=1000
batch.min.size=3
monitoring.cache.hit.rate.alert.threshold=0.50
```

## Usage Examples

### Example 1: Standard Setup (Recommended)

```properties
cache.ttl.milliseconds=86400000        # 24 hours
cache.max.size=1000                    # 1000 responses
cache.similarity.threshold=0.75        # 75% match
cache.enabled=true
batch.enabled=true
monitoring.enabled=true
```

### Example 2: Low-Volume System

```properties
cache.ttl.milliseconds=43200000        # 12 hours
cache.max.size=200                     # Smaller cache
cache.similarity.threshold=0.70        # More lenient
cache.enabled=true
batch.enabled=false                    # Batching not needed
monitoring.enabled=false
```

### Example 3: High-Volume System

```properties
cache.ttl.milliseconds=604800000       # 7 days
cache.max.size=5000                    # Large cache
cache.similarity.threshold=0.80        # Stricter matching
cache.enabled=true
batch.enabled=true                     # Aggressive batching
batch.min.size=10
monitoring.enabled=true
monitoring.cache.hit.rate.alert.threshold=0.75
```

### Example 4: API Quota Conservation

```properties
# Maximize cache benefits
cache.ttl.milliseconds=604800000       # 7 days
cache.max.size=3000
cache.similarity.threshold=0.65        # Very lenient
cache.enabled=true
batch.enabled=true
batch.min.size=5
monitoring.cache.hit.rate.alert.threshold=0.80  # Alert if <80% hits
```

## Tuning Guide

### When to Adjust

**Increase `cache.max.size` if:**
- Cache frequently fills up (see >90% usage)
- Low hit rate due to cache eviction
- System has memory available

**Decrease `cache.similarity.threshold` if:**
- Cache hit rate too low (<50%)
- Want to catch more variations of same question
- Accept some false positives

**Increase `cache.similarity.threshold` if:**
- Getting irrelevant cached responses
- Want only very similar matches
- More API calls acceptable

**Reduce `cache.ttl.milliseconds` if:**
- Responses become outdated frequently
- Documentation updates regularly
- Want fresh responses more often

**Increase `batch.min.size` if:**
- Too many small batches being created
- Want to batch more queries together
- Have high API quota

## Monitoring Cache Performance

### Key Metrics to Track

```
Cache Hit Rate = Total Hits / Total Queries

Example:
- 1000 queries received
- 156 hits from cache
- Hit rate = 156 / 1000 = 15.6%

Expected rates:
- Day 1:   5-10%  (cache warming up)
- Day 3:  50-60%  (good coverage)
- Week 1: 70-80%  (mature cache)
- Month 1: 75-85% (stabilized)
```

### Logging Sample

```
[CACHE] Stats:
  - Total entries: 245
  - Valid entries: 230
  - Expired entries: 15
  - Total hits: 1,250
  - Cache size: 24.5%
  - Hit rate: 78%
  - Avg entry age: 8.5 hours
  - Most recent entry: 2 minutes ago
```

## Troubleshooting Configuration

### High Memory Usage?
```properties
cache.max.size=500          # Reduce from 1000
cache.ttl.milliseconds=43200000  # Reduce from 86400000 (12 hrs instead of 24)
```

### Low Hit Rate (<50%)?
```properties
cache.similarity.threshold=0.65  # Reduce from 0.75
cache.ttl.milliseconds=604800000 # Increase to 7 days
```

### Too Many API Calls?
```properties
cache.similarity.threshold=0.60  # Much more lenient
batch.enabled=true
batch.min.size=3
```

### Stale Responses?
```properties
cache.ttl.milliseconds=21600000  # Reduce to 6 hours
```


